package com.diego.dj

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import com.diego.dj.model.ImportedStemSet
import com.diego.dj.model.Stem
import com.diego.dj.model.TrackId
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

internal data class StemSetFiles(
    val set: ImportedStemSet,
    val files: Map<Stem, File>,
)

/**
 * Almacén filesystem-first de sets de stems generados fuera del dispositivo (Demucs en PC).
 *
 * Un set es un directorio con los cuatro ficheros `vocals/drums/bass/other` bajo cualquiera de
 * los roots privados de la app. La importación SAF copia con temporales y commit por rename en
 * el mismo filesystem; un set a medio copiar nunca es visible para [scan]. La validación de
 * audio (sample rate, alineación) es del engine al cargar: aquí solo se valida la estructura.
 */
internal class StemSetStore(
    private val roots: List<File>,
    private val contentResolver: ContentResolver? = null,
) {
    fun scan(): List<StemSetFiles> {
        val sets = LinkedHashMap<String, StemSetFiles>()
        for (root in roots) {
            val directories = root.listFiles { file: File -> file.isDirectory } ?: continue
            for (directory in directories.sortedBy { it.name.lowercase() }) {
                val files = resolveStemFiles(directory) ?: continue
                val name = directory.name.trim()
                if (name.isEmpty() || sets.containsKey(name.lowercase())) continue
                sets[name.lowercase()] = StemSetFiles(
                    set = ImportedStemSet(trackId = stableStemTrackId(name), name = name),
                    files = files,
                )
            }
        }
        return sets.values.toList()
    }

    fun findByTrackId(trackId: TrackId): StemSetFiles? =
        scan().firstOrNull { it.set.trackId == trackId }

    /**
     * Importa desde un árbol SAF: si la carpeta elegida contiene los cuatro stems es un set;
     * si no, cada subcarpeta con los cuatro stems es un set. Devuelve cuántos sets se copiaron.
     */
    fun importFromTree(tree: Uri): Result<Int> {
        val resolver = contentResolver ?: return Result.failure(IOException("resolver unavailable"))
        val primaryRoot = roots.firstOrNull() ?: return Result.failure(IOException("no stems root"))
        return runCatching {
            val treeDocumentId = DocumentsContract.getTreeDocumentId(tree)
            val rootChildren = listChildren(resolver, tree, treeDocumentId)
            val rootName = queryDisplayName(resolver, tree, treeDocumentId) ?: "stems"
            val directImport = matchStemDocuments(rootChildren)
            if (directImport != null) {
                importSet(resolver, tree, primaryRoot, rootName, directImport)
                return@runCatching 1
            }
            var imported = 0
            for (child in rootChildren.filter { it.isDirectory }) {
                val grandChildren = listChildren(resolver, tree, child.documentId)
                val stems = matchStemDocuments(grandChildren) ?: continue
                importSet(resolver, tree, primaryRoot, child.displayName, stems)
                imported++
            }
            imported
        }
    }

    private fun resolveStemFiles(directory: File): Map<Stem, File>? {
        val children = directory.listFiles { file: File -> file.isFile } ?: return null
        val resolved = HashMap<Stem, File>(Stem.entries.size)
        for (stem in Stem.entries) {
            val match = children.firstOrNull { file ->
                file.length() > 0L && stemForFileName(file.name) == stem
            } ?: return null
            resolved[stem] = match
        }
        return resolved
    }

    private data class ChildDocument(
        val documentId: String,
        val displayName: String,
        val isDirectory: Boolean,
    )

    private fun listChildren(
        resolver: ContentResolver,
        tree: Uri,
        parentDocumentId: String,
    ): List<ChildDocument> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocumentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        val children = ArrayList<ChildDocument>()
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val documentId = cursor.getString(0) ?: continue
                val displayName = cursor.getString(1) ?: continue
                val mimeType = cursor.getString(2)
                children.add(
                    ChildDocument(
                        documentId = documentId,
                        displayName = displayName,
                        isDirectory = mimeType == DocumentsContract.Document.MIME_TYPE_DIR,
                    ),
                )
            }
        }
        return children
    }

    private fun queryDisplayName(resolver: ContentResolver, tree: Uri, documentId: String): String? {
        val documentUri = DocumentsContract.buildDocumentUriUsingTree(tree, documentId)
        val projection = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        return resolver.query(documentUri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    private fun matchStemDocuments(children: List<ChildDocument>): Map<Stem, ChildDocument>? {
        val matched = HashMap<Stem, ChildDocument>(Stem.entries.size)
        for (stem in Stem.entries) {
            val match = children.firstOrNull { child ->
                !child.isDirectory && stemForFileName(child.displayName) == stem
            } ?: return null
            matched[stem] = match
        }
        return matched
    }

    private fun importSet(
        resolver: ContentResolver,
        tree: Uri,
        primaryRoot: File,
        rawName: String,
        stems: Map<Stem, ChildDocument>,
    ) {
        val name = sanitizeSetName(rawName)
        val target = File(primaryRoot, name)
        if (target.isDirectory && resolveStemFiles(target) != null) return // ya importado
        if (!primaryRoot.isDirectory && !primaryRoot.mkdirs()) throw IOException("cannot create stems root")
        val staged = ArrayList<Pair<File, File>>(Stem.entries.size)
        try {
            target.mkdirs()
            for ((stem, document) in stems) {
                val extension = document.displayName.substringAfterLast('.', "flac").lowercase()
                val committed = File(target, "${stemFileBaseName(stem)}.$extension")
                val temporary = File(target, "${committed.name}.tmp")
                val documentUri = DocumentsContract.buildDocumentUriUsingTree(tree, document.documentId)
                val input = resolver.openInputStream(documentUri)
                    ?: throw IOException("cannot open ${document.displayName}")
                input.use { source ->
                    FileOutputStream(temporary).use { output ->
                        source.copyTo(output)
                        output.fd.sync()
                    }
                }
                if (temporary.length() <= 0L) throw IOException("empty stem ${document.displayName}")
                staged.add(temporary to committed)
            }
            for ((temporary, committed) in staged) {
                if (!temporary.renameTo(committed)) throw IOException("cannot commit ${committed.name}")
            }
        } catch (error: Exception) {
            target.deleteRecursively()
            throw error
        }
    }

    companion object {
        private val STEM_EXTENSIONS = setOf("flac", "wav", "mp3", "m4a", "aac", "ogg", "opus")

        fun stemForFileName(fileName: String): Stem? {
            val extension = fileName.substringAfterLast('.', "").lowercase()
            if (extension !in STEM_EXTENSIONS) return null
            return when (fileName.substringBeforeLast('.').trim().lowercase()) {
                "vocals", "vocal", "voz" -> Stem.VOCALS
                "drums", "drum", "bateria", "batería" -> Stem.DRUMS
                "bass", "bajo" -> Stem.BASS
                "other", "music", "otros" -> Stem.OTHER
                else -> null
            }
        }

        fun stemFileBaseName(stem: Stem): String = when (stem) {
            Stem.VOCALS -> "vocals"
            Stem.DRUMS -> "drums"
            Stem.BASS -> "bass"
            Stem.OTHER -> "other"
        }

        fun sanitizeSetName(rawName: String): String {
            val cleaned = rawName.trim()
                .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
                .take(120)
                .trim('.', ' ')
            return cleaned.ifEmpty { "stems" }
        }

        /**
         * Identidad estable derivada del nombre, en un espacio separado (bit 40) de los ids de
         * biblioteca que provienen del hash de contenido.
         */
        fun stableStemTrackId(name: String): TrackId {
            var hash = 1125899906842597L
            for (character in name.lowercase()) {
                hash = 31L * hash + character.code
            }
            return TrackId((hash and 0xFF_FFFF_FFFFL) or (1L shl 40))
        }
    }
}
