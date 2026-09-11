package com.JOSEPH.sportreminder.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate

// Un exercice individuel. objectifHebdo = nombre de fois par semaine visé (0 = hors quota,
// utilisé uniquement par le gainage lecture qui n'a pas de notion d'objectif/case verte).
// dureeMinutes = durée d'une session, utilisée pour préremplir le minuteur. priorite sert
// uniquement de départage en cas d'égalité de retard entre plusieurs exercices (plus petit =
// prioritaire). actif = false pour un exercice mis en pause (ex: le pullover en attendant la fin
// d'une tendinite) : exclu de la sélection de notif et de la grille d'accueil.
data class Exercise(
    val id: Long = 0,
    val nom: String,
    val description: String,
    val objectifHebdo: Int,
    val dureeMinutes: Int,
    val actif: Boolean,
    val priorite: Int
)

// Une occurrence "faite" d'un exercice un jour donné. Idempotent (une seule entrée par
// exercice × jour, voir UNIQUE(exerciseId, date)) : cocher "Fait" deux fois le même jour ne
// gonfle pas le compteur hebdo.
data class ExerciseLog(
    val id: Long = 0,
    val exerciseId: Long,
    val epochDay: Long,
    val completedAt: Long
)

// Un texte d'encouragement générique (pas lié à un exercice précis), affiché de façon aléatoire
// et éphémère pendant les minuteurs (voir TimerScreen).
data class Encouragement(
    val id: Long = 0,
    val text: String
)

// Base SQLite volontairement simple (pas de Room). Toutes les méthodes sont synchrones — à
// appeler depuis une coroutine (Dispatchers.IO) côté UI, jamais directement sur le thread
// principal.
class AppDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    companion object {
        private const val DB_NAME = "sport_reminder.db"
        private const val DB_VERSION = 5
        private const val EXERCISE_COLUMNS = "id, nom, description, objectifHebdo, dureeMinutes, actif, priorite"

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: AppDatabase(context).also { instance = it }
            }
    }

    override fun onCreate(db: SQLiteDatabase) {
        createExerciseTables(db)
        createEncouragementTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        var version = oldVersion
        if (version < 3) {
            // L'ancien système séance A/B/C/session globale est entièrement remplacé par les
            // exercices individuels + exercise_log : ces tables n'ont plus d'utilité, et
            // motivation_phrase change de schéma (exerciseId au lieu de seance).
            db.execSQL("DROP TABLE IF EXISTS seance_log")
            db.execSQL("DROP TABLE IF EXISTS session_log")
            db.execSQL("DROP TABLE IF EXISTS motivation_phrase")
            createExerciseTables(db) // table exercise déjà créée avec dureeMinutes ci-dessous
            version = 4
        }
        if (version < 4) {
            db.execSQL("ALTER TABLE exercise ADD COLUMN dureeMinutes INTEGER NOT NULL DEFAULT 5")
            createEncouragementTable(db)
        }
        if (version < 5) {
            // Les rappels par exercice (heure fixe + escalade) et les phrases de motivation qui
            // leur étaient associées sont remplacés par le flux "programme ta séance" (voir
            // SessionScheduleState/SessionPromptScheduler) : ces tables n'ont plus d'utilité.
            db.execSQL("DROP TABLE IF EXISTS reminder")
            db.execSQL("DROP TABLE IF EXISTS motivation_phrase")
        }
    }

    private fun createExerciseTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE exercise (
                id            INTEGER PRIMARY KEY AUTOINCREMENT,
                nom           TEXT    NOT NULL,
                description   TEXT    NOT NULL,
                objectifHebdo INTEGER NOT NULL DEFAULT 3,
                dureeMinutes  INTEGER NOT NULL DEFAULT 5,
                actif         INTEGER NOT NULL DEFAULT 1,
                priorite      INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE exercise_log (
                id          INTEGER PRIMARY KEY AUTOINCREMENT,
                exerciseId  INTEGER NOT NULL,
                date        INTEGER NOT NULL,
                completedAt INTEGER NOT NULL,
                UNIQUE(exerciseId, date)
            )
            """.trimIndent()
        )
        seedExercises(db)
    }

    private fun createEncouragementTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE encouragement (
                id   INTEGER PRIMARY KEY AUTOINCREMENT,
                text TEXT    NOT NULL
            )
            """.trimIndent()
        )
        seedEncouragements(db)
    }

    private fun seedExercises(db: SQLiteDatabase) {
        for (seed in EXERCISE_SEED) {
            val values = ContentValues().apply {
                put("nom", seed.nom)
                put("description", seed.description)
                put("objectifHebdo", seed.objectifHebdo)
                put("dureeMinutes", seed.dureeMinutes)
                put("actif", if (seed.actif) 1 else 0)
                put("priorite", seed.priorite)
            }
            db.insert("exercise", null, values)
        }
    }

    private fun seedEncouragements(db: SQLiteDatabase) {
        for (text in ENCOURAGEMENT_SEED) {
            val values = ContentValues().apply { put("text", text) }
            db.insert("encouragement", null, values)
        }
    }

    // --- Exercices ---

    private fun exerciseFromCursor(cursor: android.database.Cursor) = Exercise(
        id = cursor.getLong(0),
        nom = cursor.getString(1),
        description = cursor.getString(2),
        objectifHebdo = cursor.getInt(3),
        dureeMinutes = cursor.getInt(4),
        actif = cursor.getInt(5) != 0,
        priorite = cursor.getInt(6)
    )

    fun getExercises(activeOnly: Boolean = false): List<Exercise> {
        val exercises = mutableListOf<Exercise>()
        val where = if (activeOnly) "WHERE actif = 1" else ""
        readableDatabase.rawQuery(
            "SELECT $EXERCISE_COLUMNS FROM exercise $where ORDER BY priorite, id",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) exercises.add(exerciseFromCursor(cursor))
        }
        return exercises
    }

    fun getExercise(id: Long): Exercise? {
        readableDatabase.rawQuery(
            "SELECT $EXERCISE_COLUMNS FROM exercise WHERE id = ?",
            arrayOf(id.toString())
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return exerciseFromCursor(cursor)
        }
    }

    // Crée un nouvel exercice actif, placé en dernière priorité (départage de sélection).
    fun insertExercise(nom: String, description: String, objectifHebdo: Int, dureeMinutes: Int): Long {
        val nextPriorite = readableDatabase.rawQuery("SELECT COALESCE(MAX(priorite), 0) + 1 FROM exercise", null).use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }
        val values = ContentValues().apply {
            put("nom", nom)
            put("description", description)
            put("objectifHebdo", objectifHebdo)
            put("dureeMinutes", dureeMinutes)
            put("actif", 1)
            put("priorite", nextPriorite)
        }
        return writableDatabase.insert("exercise", null, values)
    }

    fun updateExercise(exercise: Exercise) {
        val values = ContentValues().apply {
            put("nom", exercise.nom)
            put("description", exercise.description)
            put("objectifHebdo", exercise.objectifHebdo)
            put("dureeMinutes", exercise.dureeMinutes)
            put("actif", if (exercise.actif) 1 else 0)
            put("priorite", exercise.priorite)
        }
        writableDatabase.update("exercise", values, "id = ?", arrayOf(exercise.id.toString()))
    }

    fun deleteExercise(id: Long) {
        val idArg = arrayOf(id.toString())
        writableDatabase.delete("exercise_log", "exerciseId = ?", idArg)
        writableDatabase.delete("exercise", "id = ?", idArg)
    }

    // --- Historique des exercices ---

    // Marque `exerciseId` comme fait à `date`. Idempotent (une seule entrée par exercice × jour).
    fun logExerciseCompleted(exerciseId: Long, date: LocalDate = LocalDate.now(), completedAt: Long = System.currentTimeMillis()) {
        val values = ContentValues().apply {
            put("exerciseId", exerciseId)
            put("date", date.toEpochDay())
            put("completedAt", completedAt)
        }
        writableDatabase.insertWithOnConflict("exercise_log", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun hasExerciseLogForDate(exerciseId: Long, epochDay: Long): Boolean {
        readableDatabase.rawQuery(
            "SELECT 1 FROM exercise_log WHERE exerciseId = ? AND date = ? LIMIT 1",
            arrayOf(exerciseId.toString(), epochDay.toString())
        ).use { cursor -> return cursor.moveToFirst() }
    }

    // Jours (epochDay) avec une entrée exercise_log pour `exerciseId`, entre `from` et `to`
    // inclus. Utilisé pour la grille hebdo de l'accueil et le calcul du retard sur objectif.
    fun getExerciseLogEpochDays(exerciseId: Long, from: LocalDate, to: LocalDate): Set<Long> {
        val days = mutableSetOf<Long>()
        readableDatabase.rawQuery(
            "SELECT date FROM exercise_log WHERE exerciseId = ? AND date BETWEEN ? AND ?",
            arrayOf(exerciseId.toString(), from.toEpochDay().toString(), to.toEpochDay().toString())
        ).use { cursor ->
            while (cursor.moveToNext()) days.add(cursor.getLong(0))
        }
        return days
    }

    // --- Encouragements (affichés pendant les minuteurs, voir TimerScreen) ---

    fun getEncouragements(): List<Encouragement> {
        val list = mutableListOf<Encouragement>()
        readableDatabase.rawQuery("SELECT id, text FROM encouragement ORDER BY id", null).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(Encouragement(id = cursor.getLong(0), text = cursor.getString(1)))
            }
        }
        return list
    }

    fun insertEncouragement(text: String): Long {
        val values = ContentValues().apply { put("text", text) }
        return writableDatabase.insert("encouragement", null, values)
    }

    fun updateEncouragement(encouragement: Encouragement) {
        val values = ContentValues().apply { put("text", encouragement.text) }
        writableDatabase.update("encouragement", values, "id = ?", arrayOf(encouragement.id.toString()))
    }

    fun deleteEncouragement(id: Long) {
        writableDatabase.delete("encouragement", "id = ?", arrayOf(id.toString()))
    }
}

private data class ExerciseSeed(
    val nom: String,
    val description: String,
    val objectifHebdo: Int,
    val dureeMinutes: Int,
    val actif: Boolean,
    val priorite: Int
)

// La priorité de départage demandée (chevilles puis triceps) est encodée directement dans
// `priorite`.
private val EXERCISE_SEED = listOf(
    ExerciseSeed(
        "Proprioception cheville gauche",
        "Tenir en équilibre sur la cheville gauche (coussin ou sol), stabiliser les petits mouvements. 3 à 5 minutes.",
        objectifHebdo = 3, dureeMinutes = 5, actif = true, priorite = 1
    ),
    ExerciseSeed(
        "Proprioception cheville droite",
        "Tenir en équilibre sur la cheville droite (coussin ou sol), stabiliser les petits mouvements. 3 à 5 minutes.",
        objectifHebdo = 3, dureeMinutes = 5, actif = true, priorite = 2
    ),
    ExerciseSeed(
        "Muscu cheville gauche",
        "Renforcement avec élastique ou résistance manuelle : flexion, extension, rotation. 3 séries.",
        objectifHebdo = 3, dureeMinutes = 5, actif = true, priorite = 3
    ),
    ExerciseSeed(
        "Muscu cheville droite",
        "Renforcement avec élastique ou résistance manuelle : flexion, extension, rotation. 3 séries.",
        objectifHebdo = 3, dureeMinutes = 5, actif = true, priorite = 4
    ),
    ExerciseSeed(
        "Élastique triceps",
        "Élastique accroché en hauteur, tirer le bras tendu vers le bas pour renforcer le triceps et prévenir la tendinite.",
        objectifHebdo = 3, dureeMinutes = 5, actif = true, priorite = 5
    ),
    ExerciseSeed(
        "Superman",
        "Allongé sur le ventre ou à quatre pattes, contracter le bas du dos, tenir puis relâcher. 3 séries.",
        objectifHebdo = 3, dureeMinutes = 3, actif = true, priorite = 6
    ),
    ExerciseSeed(
        "Gainage latéral",
        "Planche sur le côté, 3 x 30 secondes par côté.",
        objectifHebdo = 3, dureeMinutes = 3, actif = true, priorite = 7
    ),
    ExerciseSeed(
        "Pont fessier",
        "Allongé sur le dos, pousser le bassin vers le haut en le stabilisant. 3 séries.",
        objectifHebdo = 3, dureeMinutes = 5, actif = true, priorite = 8
    ),
    ExerciseSeed(
        "Squat bulgare",
        "Un pied surélevé derrière, fente sur la jambe avant. 3 séries par jambe.",
        objectifHebdo = 3, dureeMinutes = 5, actif = true, priorite = 9
    ),
    ExerciseSeed(
        "Dumbbell pullover",
        "Haltère au-dessus de la tête allongé, extension des bras. En pause en attendant la fin de la tendinite triceps — à réactiver plus tard.",
        objectifHebdo = 3, dureeMinutes = 5, actif = false, priorite = 10
    ),
    ExerciseSeed(
        "Gainage lecture",
        "Gainage en lisant, hors quota hebdo : logue simplement une session de 10, 20 ou 30 minutes.",
        objectifHebdo = 0, dureeMinutes = 20, actif = true, priorite = 0
    )
)

private val ENCOURAGEMENT_SEED = listOf(
    "TU ES UNE MACHINE 🔥",
    "ENCORE UN PEU, LÉGENDE 💪",
    "LE FUTUR TE REGARDE 🌆",
    "PUISE DANS LE NÉON ⚡",
    "RIEN NE PEUT T'ARRÊTER 🚀",
    "MODE TURBO ACTIVÉ 🏁",
    "TU DEVIENS LÉGENDAIRE ✨",
    "CHAQUE SECONDE COMPTE 🌌",
    "RESPIRE, ET FONCE 🌀",
    "TON MEILLEUR TOI T'ATTEND 🌠"
)
