package app.nutrifood.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Format d'une sauvegarde : un fichier JSON lisible, avec tout ce que j'ai saisi (journal, courses,
 * placard, semaine, produits scannés, poids, mes recettes, favoris, profil et objectifs).
 */
object BackupFormat {
    const val KIND = "nutrifood-sauvegarde"
    const val VERSION = 1
    val TABLES = listOf("journal", "shopping", "pantry", "plan", "product", "weight")
    /** Réglages sauvegardés (fichiers SharedPreferences). */
    val PREFS = listOf("profil", "objectifs", "recettes")

    data class Content(val created: String, val tables: Map<String, JSONArray>, val prefs: Map<String, JSONObject>, val ownRecipes: String?)

    fun encode(c: Content): String = JSONObject().apply {
        put("type", KIND); put("version", VERSION); put("date", c.created)
        put("tables", JSONObject().apply { c.tables.forEach { (k, v) -> put(k, v) } })
        put("reglages", JSONObject().apply { c.prefs.forEach { (k, v) -> put(k, v) } })
        // Mes recettes : le fichier tel quel (tableau ou objet JSON)
        c.ownRecipes?.takeIf { it.isNotBlank() }?.let { put("mesRecettes", org.json.JSONTokener(it).nextValue()) }
    }.toString()

    /** Lit une sauvegarde ; message clair si ce n'en est pas une. */
    fun decode(text: String): Content {
        val o = runCatching { JSONObject(text) }.getOrElse { throw IllegalArgumentException("Ce fichier n'est pas une sauvegarde de Nutrifood.") }
        require(o.optString("type") == KIND) { "Ce fichier n'est pas une sauvegarde de Nutrifood." }
        require(o.optInt("version") <= VERSION) { "Sauvegarde faite avec une version plus récente de Nutrifood : mets l'appli à jour." }
        val t = o.optJSONObject("tables") ?: JSONObject()
        val p = o.optJSONObject("reglages") ?: JSONObject()
        return Content(o.optString("date"), TABLES.mapNotNull { k -> t.optJSONArray(k)?.let { k to it } }.toMap(),
            PREFS.mapNotNull { k -> p.optJSONObject(k)?.let { k to it } }.toMap(), o.opt("mesRecettes")?.takeIf { it != JSONObject.NULL }?.toString())
    }

    /** « 412 repas notés · 23 articles de courses · … » */
    fun summary(c: Content): String {
        val n = { k: String -> c.tables[k]?.length() ?: 0 }
        val recipes = c.ownRecipes?.let { t ->
            runCatching { when (val v = org.json.JSONTokener(t).nextValue()) { is JSONArray -> v.length(); is JSONObject -> v.optJSONArray("recettes")?.length(); else -> null } }.getOrNull()
        } ?: 0
        val days = c.tables["journal"]?.let { a -> (0 until a.length()).map { a.getJSONObject(it).optString("day") }.toSet().size } ?: 0
        fun pl(v: Int, one: String, many: String) = "$v " + if (v > 1) many else one
        return listOfNotNull(
            pl(n("journal"), "aliment noté", "aliments notés") + " sur " + pl(days, "jour", "jours"),
            n("shopping").takeIf { it > 0 }?.let { pl(it, "article de courses", "articles de courses") },
            n("pantry").takeIf { it > 0 }?.let { "$it dans le placard" },
            n("plan").takeIf { it > 0 }?.let { pl(it, "repas prévu", "repas prévus") },
            n("product").takeIf { it > 0 }?.let { pl(it, "produit scanné", "produits scannés") },
            n("weight").takeIf { it > 0 }?.let { pl(it, "pesée", "pesées") },
            recipes.takeIf { it > 0 }?.let { pl(it, "recette à moi", "recettes à moi") },
        ).joinToString(" · ")
    }

    /** Réglages en JSON typé, pour les relire tels quels. */
    fun prefsToJson(all: Map<String, *>): JSONObject = JSONObject().apply {
        all.forEach { (k, v) ->
            when (v) {
                is Boolean -> put(k, JSONObject().put("t", "b").put("v", v))
                is Int -> put(k, JSONObject().put("t", "i").put("v", v))
                is Long -> put(k, JSONObject().put("t", "l").put("v", v))
                is Float -> put(k, JSONObject().put("t", "f").put("v", v.toDouble()))
                is String -> put(k, JSONObject().put("t", "s").put("v", v))
                is Set<*> -> put(k, JSONObject().put("t", "set").put("v", JSONArray(v.map { it.toString() })))
            }
        }
    }

    /** Nom du fichier de sauvegarde du jour. */
    fun fileName(d: LocalDate) = "Nutrifood-$d.json"

    /** Sauvegardes automatiques à supprimer : on garde les [keep] plus récentes. */
    fun toPrune(names: List<String>, keep: Int): List<String> =
        names.filter { Regex("""Nutrifood-\d{4}-\d{2}-\d{2}\.json""").matches(it) }.sortedDescending().drop(keep)
}

/** Sauvegarde et restauration de toutes mes données. */
class Backup(private val context: Context, private val db: Db, private val recipes: RecipeStore, private val profile: ProfileStore, private val goals: Goals) {
    private val settings = context.getSharedPreferences("sauvegarde", Context.MODE_PRIVATE)

    fun export(): String = BackupFormat.encode(BackupFormat.Content(
        LocalDateTime.now().withNano(0).toString(),
        BackupFormat.TABLES.associateWith { db.dump(it) },
        BackupFormat.PREFS.associateWith { BackupFormat.prefsToJson(context.getSharedPreferences(it, Context.MODE_PRIVATE).all) },
        recipes.ownRecipesFile.takeIf { it.exists() }?.readText(),
    ))

    /** Remplace toutes mes données par celles de la sauvegarde ; l'état d'avant est gardé dans l'appli, au cas où. */
    fun restore(c: BackupFormat.Content) {
        File(context.filesDir, "avant-restauration.json").writeText(export())
        db.replaceAll(c.tables)
        c.prefs.forEach { (name, o) ->
            val e = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
            o.keys().forEach { k ->
                val x = o.getJSONObject(k)
                when (x.optString("t")) {
                    "b" -> e.putBoolean(k, x.getBoolean("v")); "i" -> e.putInt(k, x.getInt("v")); "l" -> e.putLong(k, x.getLong("v"))
                    "f" -> e.putFloat(k, x.getDouble("v").toFloat()); "s" -> e.putString(k, x.getString("v"))
                    "set" -> e.putStringSet(k, x.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() })
                }
            }
            e.commit()
        }
        val own = recipes.ownRecipesFile
        if (c.ownRecipes != null) own.writeText(c.ownRecipes) else own.delete()
        recipes.reload(); profile.reload(); goals.reload()
    }

    // ------------------------------------------------------------------ sauvegarde automatique dans un dossier

    /** Dossier choisi pour les sauvegardes automatiques (null : désactivées). */
    var folder: Uri?
        get() = settings.getString("dossier", null)?.let(Uri::parse)
        set(v) { settings.edit().putString("dossier", v?.toString()).apply() }

    val lastAuto: Long get() = settings.getLong("derniere", 0)
    val lastError: String? get() = settings.getString("erreur", null)

    /** Nom lisible du dossier choisi. */
    fun folderName(): String? = folder?.let { u ->
        runCatching { DocumentsContract.getTreeDocumentId(u).substringAfter(':').ifBlank { "Stockage" } }.getOrNull()
    }

    /** Écrit la sauvegarde du jour dans le dossier choisi (remplace celle du jour) et garde les [keep] plus récentes. */
    fun saveToFolder(keep: Int = 14) {
        val tree = folder ?: return
        try {
            val r = context.contentResolver
            val rootId = DocumentsContract.getTreeDocumentId(tree)
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, rootId)
            val existing = HashMap<String, String>()
            r.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                while (c.moveToNext()) existing[c.getString(1)] = c.getString(0)
            } ?: error("dossier inaccessible")
            val name = BackupFormat.fileName(LocalDate.now())
            val doc = existing[name]?.let { DocumentsContract.buildDocumentUriUsingTree(tree, it) }
                ?: DocumentsContract.createDocument(r, DocumentsContract.buildDocumentUriUsingTree(tree, rootId), "application/json", name)
                ?: error("impossible de créer le fichier")
            r.openOutputStream(doc, "wt")!!.use { it.write(export().toByteArray()) }
            BackupFormat.toPrune((existing.keys + name).toList(), keep).forEach { old ->
                existing[old]?.let { runCatching { DocumentsContract.deleteDocument(r, DocumentsContract.buildDocumentUriUsingTree(tree, it)) } }
            }
            settings.edit().putLong("derniere", System.currentTimeMillis()).remove("erreur").apply()
            // Entrepôt (s'il est installé) envoie tout de suite la sauvegarde vers l'ordinateur
            runCatching { context.sendBroadcast(android.content.Intent("app.entrepot.SAUVEGARDE_PRETE").setPackage("app.entrepot")) }
        } catch (e: Exception) {
            settings.edit().putString("erreur", e.message ?: e.javaClass.simpleName).apply()
            throw e
        }
    }
}
