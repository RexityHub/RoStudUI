package com.rexity.mobilestudio.core.storage

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.rexity.mobilestudio.core.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.util.UUID

class ProjectRepository(private val context: Context) {

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    private val projectsDir = File(context.filesDir, "projects").apply { mkdirs() }
    private val backupsDir = File(context.filesDir, "backups").apply { mkdirs() }

    suspend fun listProjects(): List<StudioProject> = withContext(Dispatchers.IO) {
        projectsDir.listFiles { file -> file.extension == "msproj" }
            ?.mapNotNull { file ->
                runCatching {
                    val project = json.decodeFromString<StudioProject>(file.readText())
                    project.copy(sizeBytes = file.length())
                }.getOrNull()
            }
            ?.sortedByDescending { it.lastModified }
            ?: emptyList()
    }

    suspend fun createProject(name: String, template: ProjectTemplate): StudioProject = withContext(Dispatchers.IO) {
        val project = StudioProject(name = name.trim().ifEmpty { "Untitled Place" }, template = template)
        saveProject(project)
    }

    suspend fun saveProject(project: StudioProject): StudioProject = withContext(Dispatchers.IO) {
        val updated = project.copy(lastModified = System.currentTimeMillis())
        val file = File(projectsDir, "${updated.id}.msproj")
        file.writeText(json.encodeToString(updated))
        updated.copy(sizeBytes = file.length())
    }

    suspend fun createBackup(project: StudioProject): File = withContext(Dispatchers.IO) {
        val backupFile = File(backupsDir, "${project.name}_${System.currentTimeMillis()}.msproj.bak")
        backupFile.writeText(json.encodeToString(project))
        backupFile
    }

    suspend fun renameProject(projectId: String, newName: String): StudioProject? = withContext(Dispatchers.IO) {
        val existing = loadProject(projectId) ?: return@withContext null
        saveProject(existing.copy(name = newName.trim()))
    }

    suspend fun duplicateProject(projectId: String): StudioProject? = withContext(Dispatchers.IO) {
        val existing = loadProject(projectId) ?: return@withContext null
        val copy = existing.copy(
            id = UUID.randomUUID().toString(),
            name = "${existing.name} (Copy)",
            createdAt = System.currentTimeMillis(),
            lastModified = System.currentTimeMillis()
        )
        saveProject(copy)
    }

    suspend fun deleteProject(projectId: String): Boolean = withContext(Dispatchers.IO) {
        File(projectsDir, "$projectId.msproj").delete()
    }

    suspend fun loadProject(projectId: String): StudioProject? = withContext(Dispatchers.IO) {
        val file = File(projectsDir, "$projectId.msproj")
        if (!file.exists()) return@withContext null
        runCatching { json.decodeFromString<StudioProject>(file.readText()) }.getOrNull()
    }

    suspend fun exportToRbxlx(project: StudioProject, destinationUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val xmlContent = RbxlxCodec.serialize(project)
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                out.write(xmlContent.toByteArray(Charsets.UTF_8))
            } ?: error("Unable to open output stream")
        }
    }

    suspend fun importFromUri(sourceUri: Uri, fallbackName: String): Result<StudioProject> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
                ?: error("Unable to read selected file")

            // Detect binary .rbxl header ("<roblox!") vs XML .rbxlx ("<roblox ")
            val header = bytes.take(8).toByteArray().toString(Charsets.US_ASCII)
            if (header.startsWith("<roblox!")) {
                error("Binary .rbxl format detected. Please convert to XML .rbxlx in desktop Studio before importing.")
            }

            val text = bytes.toString(Charsets.UTF_8)
            val project = if (text.trimStart().startsWith("<roblox")) {
                RbxlxCodec.parse(text, fallbackName)
            } else {
                json.decodeFromString<StudioProject>(text).copy(
                    id = UUID.randomUUID().toString(),
                    lastModified = System.currentTimeMillis()
                )
            }
            saveProject(project)
        }
    }
}

object RbxlxCodec {
    fun serialize(project: StudioProject): String = buildString {
        appendLine("""<roblox version="4">""")
        project.rootInstances.forEach { writeInstance(it, 1, this) }
        appendLine("</roblox>")
    }

    private fun writeInstance(inst: RobloxInstance, indent: Int, sb: StringBuilder) {
        val pad = "  ".repeat(indent)
        sb.appendLine("""$pad<Item class="${inst.className.name}" referent="${inst.id}">""")
        sb.appendLine("""$pad  <Properties>""")
        sb.appendLine("""$pad    <string name="Name">${escapeXml(inst.name)}</string>""")
        if (inst.className.isScript) {
            sb.appendLine("""$pad    <ProtectedString name="Source"><![CDATA[${inst.source}]]></ProtectedString>""")
        } else if (inst.className == InstanceClass.Part || inst.className == InstanceClass.SpawnLocation) {
            sb.appendLine("""$pad    <bool name="Anchored">${inst.anchored}</bool>""")
            sb.appendLine("""$pad    <bool name="CanCollide">${inst.canCollide}</bool>""")
            sb.appendLine("""$pad    <float name="Transparency">${inst.transparency}</float>""")
            sb.appendLine("""$pad    <Vector3 name="size"><X>${inst.size.x}</X><Y>${inst.size.y}</Y><Z>${inst.size.z}</Z></Vector3>""")
        }
        sb.appendLine("""$pad  </Properties>""")
        inst.children.forEach { writeInstance(it, indent + 1, sb) }
        sb.appendLine("""$pad</Item>""")
    }

    fun parse(xml: String, projectName: String): StudioProject {
        val parser = Xml.newPullParser()
        parser.setInput(xml.reader())
        val stack = ArrayDeque<MutableNode>()
        val roots = mutableListOf<RobloxInstance>()
        var currentPropName = ""
        var currentTag = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name
                    if (currentTag == "Item") {
                        val rawClass = parser.getAttributeValue(null, "class") ?: "Folder"
                        val mapped = InstanceClass.entries.find { it.name == rawClass } ?: InstanceClass.Folder
                        stack.addLast(MutableNode(name = rawClass, className = mapped))
                    } else if (currentTag in listOf("string", "ProtectedString", "bool", "float")) {
                        currentPropName = parser.getAttributeValue(null, "name") ?: ""
                    }
                }
                XmlPullParser.TEXT -> {
                    val text = parser.text ?: ""
                    val node = stack.lastOrNull()
                    if (node != null && text.isNotBlank()) {
                        when {
                            currentTag == "string" && currentPropName == "Name" -> node.name = text
                            currentTag == "ProtectedString" && currentPropName == "Source" -> node.source = text
                            currentTag == "bool" && currentPropName == "Anchored" -> node.anchored = text.toBoolean()
                            currentTag == "bool" && currentPropName == "CanCollide" -> node.canCollide = text.toBoolean()
                            currentTag == "float" && currentPropName == "Transparency" -> node.transparency = text.toFloatOrNull() ?: 0f
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "Item" && stack.isNotEmpty()) {
                        val completed = stack.removeLast().toImmutable()
                        if (stack.isEmpty()) roots.add(completed)
                        else stack.last().children.add(completed)
                    }
                    currentPropName = ""
                }
            }
            event = parser.next()
        }

        return StudioProject(
            name = projectName,
            template = ProjectTemplate.EMPTY,
            rootInstances = roots.ifEmpty { defaultHierarchy(ProjectTemplate.BASEPLATE) }
        )
    }

    private class MutableNode(
        var name: String,
        val className: InstanceClass,
        var source: String = "",
        var anchored: Boolean = true,
        var canCollide: Boolean = true,
        var transparency: Float = 0f,
        val children: MutableList<RobloxInstance> = mutableListOf()
    ) {
        fun toImmutable() = RobloxInstance(
            name = name,
            className = className,
            source = source,
            anchored = anchored,
            canCollide = canCollide,
            transparency = transparency,
            children = children
        )
    }

    private fun escapeXml(s: String) = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}
