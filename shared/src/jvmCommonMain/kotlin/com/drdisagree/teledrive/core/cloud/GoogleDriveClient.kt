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
import kotlinx.serialization.json.put

class GoogleDriveClient(
    private val endpoints: CloudEndpoints,
    private val accessToken: suspend () -> String
) : CloudDriveClient {

    override suspend fun accountName(): String {
        val user = get("/about", "fields" to "user(displayName,emailAddress)").child("user")
        return user?.text("emailAddress") ?: user?.text("displayName").orEmpty()
    }

    override suspend fun quota(): CloudQuota {
        val quota = get("/about", "fields" to "storageQuota(limit,usage)").child("storageQuota")
        return CloudQuota(quota?.long("usage") ?: 0, quota?.long("limit"))
    }

    override suspend fun list(folderId: String?, page: String?): CloudPage {
        val answer = get(
            "/files",
            "q" to "'${escape(folderId ?: ROOT)}' in parents and trashed = false",
            "fields" to "nextPageToken,files($FIELDS)",
            "orderBy" to "folder,name_natural",
            "pageSize" to PAGE_SIZE,
            "pageToken" to page
        )
        return CloudPage(answer.list("files").map(::entryOf), answer.text("nextPageToken"))
    }

    override suspend fun open(id: String, exportMimeType: String?, offset: Long): InputStream {
        val path = "${endpoints.api}/files/${CloudHttp.encode(id)}"
        val url = if (exportMimeType != null) {
            "$path/export?${CloudHttp.query("mimeType" to exportMimeType)}"
        } else {
            "$path?alt=media"
        }
        val headers = authorized()
        return withContext(Dispatchers.IO) { CloudHttp.stream(url, headers, offset) }
    }

    override suspend fun findChild(folderId: String?, name: String): CloudEntry? = get(
        "/files",
        "q" to "'${escape(folderId ?: ROOT)}' in parents and name = '${escape(name)}' and trashed = false",
        "fields" to "files($FIELDS)",
        "pageSize" to "10"
    ).list("files").map(::entryOf).firstOrNull()

    override suspend fun createFolder(parentId: String?, name: String): CloudEntry {
        val body = metadata(name, FOLDER, parentId)
        val headers = authorized() + JSON
        return withContext(Dispatchers.IO) {
            entryOf(
                CloudHttp.request(
                    "POST",
                    "${endpoints.api}/files?${CloudHttp.query("fields" to FIELDS)}",
                    headers,
                    body
                ).json()
            )
        }
    }

    override suspend fun share(id: String): CloudLink {
        val file = "${endpoints.api}/files/${CloudHttp.encode(id)}"
        val body = """{"role":"reader","type":"anyone"}""".encodeToByteArray()
        val headers = authorized()
        val permission = withContext(Dispatchers.IO) {
            CloudHttp.request("POST", "$file/permissions?fields=id", headers + JSON, body).json().text("id")
        } ?: throw CloudException(Reason.OTHER, "The link could not be made")
        val url = get("/files/${CloudHttp.encode(id)}", "fields" to "webViewLink").text("webViewLink")
            ?: throw CloudException(Reason.OTHER, "The file has no link")
        return CloudLink(url, permission)
    }

    override suspend fun unshare(id: String, permissionId: String) {
        val headers = authorized()
        withContext(Dispatchers.IO) {
            CloudHttp.request(
                "DELETE",
                "${endpoints.api}/files/${CloudHttp.encode(id)}/permissions/${CloudHttp.encode(permissionId)}",
                headers
            )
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
        val query = CloudHttp.query("uploadType" to "resumable", "fields" to "id")
        val url = "${endpoints.upload}/files" +
                (replaceId?.let { "/${CloudHttp.encode(it)}" }.orEmpty()) + "?$query"
        val headers = buildMap {
            putAll(authorized())
            putAll(JSON)
            put("X-Upload-Content-Type", mimeType)
            put("X-Upload-Content-Length", source.length.toString())
            /* HttpURLConnection has no PATCH, which updating a file needs. */
            if (replaceId != null) put("X-HTTP-Method-Override", "PATCH")
        }
        val session = withContext(Dispatchers.IO) {
            CloudHttp.request(
                "POST",
                url,
                headers,
                if (replaceId == null) metadata(name, mimeType, parentId) else "{}".encodeToByteArray()
            ).header("Location")
        } ?: throw CloudException(Reason.OTHER, "No upload address was given")
        return uploadInChunks(source, session, { storedBytes(session, source.length) }, onProgress)
            .json().text("id")
            ?: throw CloudException(Reason.OTHER, "The upload returned no file")
    }

    private suspend fun storedBytes(session: String, total: Long): Long = withContext(Dispatchers.IO) {
        CloudHttp.request(
            "PUT",
            session,
            mapOf("Content-Range" to "bytes */$total"),
            ByteArray(0),
            accept = { it in 200..299 || it == RESUME_INCOMPLETE }
        ).header("Range")?.substringAfterLast('-')?.toLongOrNull()?.plus(1) ?: 0L
    }

    private fun metadata(name: String, mimeType: String, parentId: String?): ByteArray =
        buildJsonObject {
            put("name", name)
            put("mimeType", mimeType)
            put("parents", JsonArray(listOf(JsonPrimitive(parentId ?: ROOT))))
        }.toString().encodeToByteArray()

    private fun entryOf(file: JsonObject): CloudEntry {
        val mimeType = file.text("mimeType").orEmpty()
        val native = mimeType.startsWith(NATIVE_PREFIX) && mimeType != FOLDER
        val export = EXPORTS[mimeType]
        val name = file.text("name").orEmpty()
        return CloudEntry(
            id = file.text("id").orEmpty(),
            name = if (export != null) "$name.${export.second}" else name,
            isFolder = mimeType == FOLDER,
            sizeBytes = if (native) null else file.long("size"),
            mimeType = export?.first ?: mimeType,
            modifiedAt = file.text("modifiedTime")
                ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
            exportMimeType = export?.first,
            downloadable = !native || export != null
        )
    }

    private suspend fun get(path: String, vararg query: Pair<String, String?>): JsonObject {
        val headers = authorized()
        return withContext(Dispatchers.IO) {
            CloudHttp.request("GET", "${endpoints.api}$path?${CloudHttp.query(*query)}", headers).json()
        }
    }

    private suspend fun authorized() = mapOf("Authorization" to "Bearer ${accessToken()}")

    private fun escape(value: String) = value.replace("\\", "\\\\").replace("'", "\\'")

    private companion object {
        const val ROOT = "root"
        const val FIELDS = "id,name,mimeType,size,modifiedTime"
        const val PAGE_SIZE = "200"
        const val NATIVE_PREFIX = "application/vnd.google-apps."
        const val FOLDER = "application/vnd.google-apps.folder"
        const val OFFICE = "application/vnd.openxmlformats-officedocument"
        val JSON = mapOf("Content-Type" to "application/json; charset=UTF-8")
        val EXPORTS = mapOf(
            "${NATIVE_PREFIX}document" to ("$OFFICE.wordprocessingml.document" to "docx"),
            "${NATIVE_PREFIX}spreadsheet" to ("$OFFICE.spreadsheetml.sheet" to "xlsx"),
            "${NATIVE_PREFIX}presentation" to ("$OFFICE.presentationml.presentation" to "pptx"),
            "${NATIVE_PREFIX}drawing" to ("image/png" to "png")
        )
    }
}
