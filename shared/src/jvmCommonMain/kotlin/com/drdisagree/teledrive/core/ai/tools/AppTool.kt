package com.drdisagree.teledrive.core.ai.tools

import com.drdisagree.teledrive.core.ai.AiAction
import com.drdisagree.teledrive.core.ai.AiDestination
import com.drdisagree.teledrive.core.ai.AiRisk
import com.drdisagree.teledrive.core.ai.AiToolSpec

/**
 * [prepare] works out exactly what would happen without doing it, so what the user approves is what
 * runs, even if the drive changes in between.
 */
class AppTool(val spec: AiToolSpec, val prepare: suspend (ToolArgs) -> Prepared)

class Prepared(
    val action: AiAction,
    val risk: AiRisk = AiRisk.NONE,
    val run: suspend () -> ToolOutput
)

class ToolOutput(
    val text: String,
    val images: List<ByteArray> = emptyList(),
    /** Files to list under the answer. */
    val files: List<String> = emptyList(),
    val open: AiDestination? = null,
    val undo: (suspend () -> Unit)? = null
)

/** The message goes to the model, so it says what to do differently. */
class ToolException(message: String) : Exception(message)
