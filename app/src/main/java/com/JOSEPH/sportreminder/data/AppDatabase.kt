package com.JOSEPH.sportreminder.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate

// Un rappel : heure fixe + jours de la semaine cochés (bitmask, bit 0 = lundi ... bit 6 = dimanche).
// Ne déclenche plus une séance fixe : l'exercice notifié est choisi dynamiquement à chaque
// déclenchement (voir ExerciseSelector), en fonction du retard sur l'objectif hebdomadaire.
data class Reminder(
    val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val daysMask: Int,
    val enabled: Boolean
)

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
// et éphémère pendant les minuteurs (voir TimerScreen). Distinct de motivation_phrase, qui sert
// aux notifications et est lié à un exercice + niveau d'insistance précis.
data class Encouragement(
    val id: Long = 0,
    val text: String
)

enum class MotivationLevel(val dbValue: String) {
    LEGER("leger"),
    INSISTANT("insistant"),
    CASH("cash")
}

// Base SQLite volontairement simple (pas de Room). Toutes les méthodes sont synchrones — à
// appeler depuis une coroutine (Dispatchers.IO) côté UI, jamais directement sur le thread
// principal.
class AppDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    companion object {
        private const val DB_NAME = "sport_reminder.db"
        private const val DB_VERSION = 4
        private const val EXERCISE_COLUMNS = "id, nom, description, objectifHebdo, dureeMinutes, actif, priorite"

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: AppDatabase(context).also { instance = it }
            }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE reminder (
                id       INTEGER PRIMARY KEY AUTOINCREMENT,
                hour     INTEGER NOT NULL,
                minute   INTEGER NOT NULL,
                daysMask INTEGER NOT NULL,
                enabled  INTEGER NOT NULL
            )
            """.trimIndent()
        )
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
        db.execSQL(
            """
            CREATE TABLE motivation_phrase (
                id         INTEGER PRIMARY KEY AUTOINCREMENT,
                exerciseId INTEGER NOT NULL,
                niveau     TEXT    NOT NULL,
                text       TEXT    NOT NULL
            )
            """.trimIndent()
        )
        seedExercises(db)
        seedMotivationPhrases(db)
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

    private fun seedMotivationPhrases(db: SQLiteDatabase) {
        // EXERCISE_SEED est inséré dans l'ordre ci-dessus sur une table fraîchement créée :
        // les id auto-incrémentés correspondent donc à la position (1-based) dans la liste.
        for ((exerciseIndex, niveau, text) in MOTIVATION_SEED) {
            val values = ContentValues().apply {
                put("exerciseId", exerciseIndex.toLong())
                put("niveau", niveau)
                put("text", text)
            }
            db.insert("motivation_phrase", null, values)
        }
    }

    private fun seedEncouragements(db: SQLiteDatabase) {
        for (text in ENCOURAGEMENT_SEED) {
            val values = ContentValues().apply { put("text", text) }
            db.insert("encouragement", null, values)
        }
    }

    // --- Rappels ---

    fun getReminders(): List<Reminder> {
        val reminders = mutableListOf<Reminder>()
        readableDatabase.rawQuery("SELECT id, hour, minute, daysMask, enabled FROM reminder ORDER BY hour, minute", null).use { cursor ->
            while (cursor.moveToNext()) {
                reminders.add(
                    Reminder(
                        id = cursor.getLong(0),
                        hour = cursor.getInt(1),
                        minute = cursor.getInt(2),
                        daysMask = cursor.getInt(3),
                        enabled = cursor.getInt(4) != 0
                    )
                )
            }
        }
        return reminders
    }

    fun insertReminder(reminder: Reminder): Long {
        val values = ContentValues().apply {
            put("hour", reminder.hour)
            put("minute", reminder.minute)
            put("daysMask", reminder.daysMask)
            put("enabled", if (reminder.enabled) 1 else 0)
        }
        return writableDatabase.insert("reminder", null, values)
    }

    fun updateReminder(reminder: Reminder) {
        val values = ContentValues().apply {
            put("hour", reminder.hour)
            put("minute", reminder.minute)
            put("daysMask", reminder.daysMask)
            put("enabled", if (reminder.enabled) 1 else 0)
        }
        writableDatabase.update("reminder", values, "id = ?", arrayOf(reminder.id.toString()))
    }

    fun deleteReminder(id: Long) {
        writableDatabase.delete("reminder", "id = ?", arrayOf(id.toString()))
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
        writableDatabase.delete("motivation_phrase", "exerciseId = ?", idArg)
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

    // Une phrase au hasard pour cet exercice + ce niveau d'agressivité (null si pas de phrase
    // seedée pour cette combinaison, ne devrait pas arriver en pratique pour un exercice actif).
    fun getRandomMotivationPhrase(exerciseId: Long, niveau: String): String? {
        readableDatabase.rawQuery(
            "SELECT text FROM motivation_phrase WHERE exerciseId = ? AND niveau = ? ORDER BY RANDOM() LIMIT 1",
            arrayOf(exerciseId.toString(), niveau)
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getString(0) else null
        }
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

// Ordre = ordre d'insertion = id auto-incrémenté (1-based) sur une table fraîche, ce que
// MOTIVATION_SEED exploite pour référencer l'exercice par sa position dans cette liste.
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

// (position 1-based dans EXERCISE_SEED, niveau, texte). Pas de phrase pour "Gainage lecture"
// (index 11) : hors quota, jamais notifié.
private val MOTIVATION_SEED = listOf(
    Triple(1, "leger", "Allez, 5 minutes de proprio, c'est le meilleur anti-entorse que tu as."),
    Triple(1, "insistant", "Toujours pas fait ta proprio cheville... tes chevilles ne se renforcent pas toutes seules."),
    Triple(1, "cash", "Bro, une entorse au spikeball ça fait mal et ça dure des semaines. Fais ta proprio cheville, maintenant."),
    Triple(2, "leger", "Allez, 5 minutes de proprio, c'est le meilleur anti-entorse que tu as."),
    Triple(2, "insistant", "Toujours pas fait ta proprio cheville... tes chevilles ne se renforcent pas toutes seules."),
    Triple(2, "cash", "Bro, une entorse au spikeball ça fait mal et ça dure des semaines. Fais ta proprio cheville, maintenant."),
    Triple(3, "leger", "Des chevilles solides = moins de peur de te tordre en défense au spikeball."),
    Triple(3, "insistant", "Ta muscu cheville attend toujours. Quelques minutes et c'est réglé."),
    Triple(3, "cash", "Bro, tes chevilles ne se renforceront pas en restant dans ta tête. Fais-le maintenant."),
    Triple(4, "leger", "Des chevilles solides = moins de peur de te tordre en défense au spikeball."),
    Triple(4, "insistant", "Ta muscu cheville attend toujours. Quelques minutes et c'est réglé."),
    Triple(4, "cash", "Bro, tes chevilles ne se renforceront pas en restant dans ta tête. Fais-le maintenant."),
    Triple(5, "leger", "On protège ce triceps, tu sais ce que ça fait de rejouer avec une tendinite."),
    Triple(5, "insistant", "Toujours pas fait ton élastique triceps... la tendinite ne prévient pas avant de revenir."),
    Triple(5, "cash", "Bro, tu veux vraiment revivre la tendinite au triceps ? Fais ton élastique, maintenant."),
    Triple(6, "leger", "2 minutes pour ton dos, avant qu'il te le fasse payer plus tard."),
    Triple(6, "insistant", "Ton dos attend toujours son Superman du jour."),
    Triple(6, "cash", "Bro, un mal de dos qui traîne ça gâche tout. Fais ton Superman, maintenant."),
    Triple(7, "leger", "Gainage latéral, 3x30 sec, ton dos et tes hanches te disent merci."),
    Triple(7, "insistant", "Ton gainage latéral n'est toujours pas fait. 3x30 sec, allez."),
    Triple(7, "cash", "Bro, 90 secondes au total et tu repousses encore ton gainage latéral. Vas-y."),
    Triple(8, "leger", "Fessiers qui bossent = bassin stable = moins de blessures en plongeon."),
    Triple(8, "insistant", "Ton pont fessier attend toujours. Quelques séries et c'est fait."),
    Triple(8, "cash", "Bro, un bassin instable ça te coûtera cher en plongeon. Fais ton pont fessier, maintenant."),
    Triple(9, "leger", "Un peu de squat bulgare, tes jambes seront plus solides sur le terrain."),
    Triple(9, "insistant", "Toujours pas de squat bulgare aujourd'hui... tes jambes t'attendent."),
    Triple(9, "cash", "Bro, tes jambes ne se renforceront pas toutes seules. Squat bulgare, maintenant."),
    Triple(10, "leger", "Pullover haltère, pour renforcer sans forcer sur le triceps."),
    Triple(10, "insistant", "Ton pullover attend toujours son tour."),
    Triple(10, "cash", "Bro, dernière ligne droite : fais ton pullover, maintenant.")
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
