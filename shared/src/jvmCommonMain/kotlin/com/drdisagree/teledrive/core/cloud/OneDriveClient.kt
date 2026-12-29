package com.drdisagree.teledrive.core.cloud

import com.drdisagree.teledrive.domain.model.CloudLink
import com.drdisagree.teledrive.core.cloud.CloudException.Reason
import com.drdisagree.teledrive.domain.model.CloudEntry
import com.drdisagree.teledrive.domain.model.CloudPage
import com.drdisagree.teledrive.domain.model.CloudQuota
import java.io.InputStream
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

class OneDriveClient(
    private val endpoints: CloudEndpoints,
    private val accessToken: suspend () -> String
) : CloudDriveClient {

    override suspend fun accountName(): String {
        val user = get("${endpoints.api}?\$select=owner").child("owner")?.child("user")
        return user?.text("email") ?: user?.text("displayName").orEmpty()
    }

    override suspend fun quota(): CloudQuota {
        val quota = get("${endpoints.api}?\$select=quota").child("quota")
        return CloudQuota(quota?.long("used") ?: 0, quota?.long("total")?.takeIf { it > 0 })
    }

    /** The next page arrives as a full address, which is only trusted on the same service. */
    override suspend fun list(folderId: String?, page: String?): CloudPage {
        if (page != null && !page.startsWith(endpoints.api.substringBefore("/me/"))) {
            throw CloudException(Reason.OTHER, "Unexpected page address")
        }
        val answer = get(
            page ?: "${item(folderId)}/children?\$top=$PAGE_SIZE&\$orderby=name&\$select=$FIELDS"
        )
        return CloudPage(answer.list("value").map(::entryOf), answer.text("@odata.nextLink"))
    }

    override suspend fun open(id: String, exportMimeType: String?, offset: Long): InputStream {
        val headers = authorized()
        return withContext(Dispatchers.IO) { CloudHttp.stream("${item(id)}/content", headers, offset) }
    }

    override suspend fun findChild(folderId: String?, name: String): CloudEntry? = try {
        entryOf(get("${child(folderId, name)}?\$select=$FIELDS"))
    } catch (e: CloudException) {
        if (e.reason != Reason.NOT_FOUND) throw e
        null
    }

    override suspend fun createFolder(parentId: String?, name: String): CloudEntry {
        val body = buildJsonObject {
            put("name", safeName(name))
            putJsonObject("folder") {}
            put(CONFLICT, "fail")
        }.toString().encodeToByteArray()
        val headers = authorized() + JSON
        return withContext(Dispatchers.IO) {
            entryOf(CloudHttp.request("POST", "${item(parentId)}/children", headers, body).json())
        }
    }

    override suspend fun share(id: String): CloudLink {
        val body = """{"type":"view","scope":"anonymous"}""".encodeToByteArray()
        val headers = authorized() + JSON
        val answer = withContext(Dispatchers.IO) {
            CloudHttp.request("POST", "${item(id)}/createLink", headers, body).json()
        }
        val url = answer.child("link")?.text("webUrl")
            ?: throw CloudException(Reason.OTHER, "The link could not be made")
        return CloudLink(url, answer.text("id").orEmpty())
    }

    override suspend fun unshare(id: String, permissionId: String) {
        val headers = authorized()
        withContext(Dispatchers.IO) {
            CloudHttp.request("DELETE", "${item(id)}/permissions/${CloudHttp.encode(permissionId)}", headers)
        }
    }

    override suspend fun upload(
        source: UploadSource,
        name: String,
        mimeType: String,
        parentId: String?,
        replaceId: String?,
        onProgress: (Long) -> Unit
    ): String {
        val target = if (replaceId != null) item(replaceId) else "${child(parentId, name)}:"
        val headers = authorized()
        val stored = if (source.length == 0L) {
            /* An upload session refuses empty files. */
            withContext(Dispatchers.IO) {
                CloudHttp.request(
                    "PUT", "$target/content", headers + ("Content-Type" to mimeType), ByteArray(0)
                )
            }
        } else {
            val body = buildJsonObject {
                putJsonObject("item") {
                    put(CONFLICT, if (replaceId != null) "replace" else "rename")
                }
            }.toString().encodeToByteArray()
            val session = withContext(Dispatchers.IO) {
                CloudHttp.request("POST", "$target/createUploadSession", headers + JSON, body)
            }.json().text("uploadUrl")
                ?: throw CloudException(Reason.OTHER, "No upload address was given")
            uploadInChunks(source, session, { storedBytes(session) }, onProgress)
        }
        return stored.json().text("id")
            ?: throw CloudException(Reason.OTHER, "The upload returned no file")
    }

    private suspend fun storedBytes(session: String): Long = withContext(Dispatchers.IO) {
        val ranges = CloudHttp.request("GET", session).json()["nextExpectedRanges"] as? JsonArray
        (ranges?.firstOrNull() as? JsonPrimitive)?.contentOrNull
            ?.substringBefore('-')?.toLongOrNull() ?: 0L
    }

    private fun item(id: String?) = "${endpoints.api}/items/${CloudHttp.encode(id ?: "root")}"

    private fun child(folderId: String?, name: String) =
        "${item(folderId)}:/${CloudHttp.encode(safeName(name))}"

    private fun entryOf(entry: JsonObject): CloudEntry {
        val isFolder = entry.child("folder") != null
        return CloudEntry(
            id = entry.text("id").orEmpty(),
            name = entry.text("name").orEmpty(),
            isFolder = isFolder,
            sizeBytes = entry.long("size"),
            mimeType = entry.child("file")?.text("mimeType") ?: "application/octet-stream",
            modifiedAt = entry.text("lastModifiedDateTime")
                ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
            downloadable = isFolder || entry.child("file") != null
        )
    }

    private suspend fun get(url: String): JsonObject {
        val headers = authorized()
        return withContext(Dispatchers.IO) { CloudHttp.request("GET", url, headers).json() }
    }

    private suspend fun authorized() = mapOf("Authorization" to "Bearer ${accessToken()}")

    internal companion object {
        private const val PAGE_SIZE = 200
        private const val FIELDS = "id,name,size,file,folder,lastModifiedDateTime"
        private const val CONFLICT = "@microsoft.graph.conflictBehavior"
        private val JSON = mapOf("Content-Type" to "application/json; charset=UTF-8")
        private val FORBIDDEN = Regex("[\"*:<>?/\\\\|]")

        /** OneDrive refuses these characters, and names ending in a space or period. */
        fun safeName(name: String): String =
            name.replace(FORBIDDEN, "_").trim().trimEnd('.').ifBlank { "_" }
    }
}
