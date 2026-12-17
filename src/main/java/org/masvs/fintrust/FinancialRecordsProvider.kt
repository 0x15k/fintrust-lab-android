package org.masvs.fintrust

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.database.MatrixCursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.net.Uri

/**
 * Provider for customer financial statement records. Resolves statements for
 * the in-app statements list and for partner read integrations that query by
 * account owner.
 */
class FinancialRecordsProvider : ContentProvider() {

    companion object {
        /** Published read endpoint for the statements table. */
        val CONTENT_URI: Uri = Uri.parse("content://org.masvs.fintrust.records/statements")

        private const val TABLE = "statements"
        private const val READ_PERMISSION = "org.masvs.fintrust.permission.READ_RECORDS"
        private val COLUMNS = arrayOf("id", "owner", "counterparty", "amount", "memo")
        private val BLOCKED_TOKENS = listOf(";", "--", "/*", "*/", "UNION ")
    }

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val context = context ?: return null
        val db = openDatabase(context)
        val secureOn = SecureModeFlags.isSecureModeOn(
            context,
            SecureModeFlags.PLANT_FINANCIAL_RECORDS_PROVIDER,
            BuildConfig.DEFAULT_SECURE,
        )
        return if (secureOn) {
            resolveForOwner(context, db, projection, selectionArgs)
        } else {
            resolveByFilter(db, projection, selection, sortOrder)
        }
    }

    private fun resolveForOwner(
        context: Context,
        db: SQLiteDatabase,
        projection: Array<out String>?,
        selectionArgs: Array<out String>?,
    ): Cursor {
        if (context.checkCallingPermission(READ_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            return MatrixCursor(projection ?: COLUMNS)
        }
        val owner = selectionArgs?.firstOrNull() ?: ""
        return db.query(TABLE, projection, "owner = ?", arrayOf(owner), null, null, null)
    }

    private fun resolveByFilter(
        db: SQLiteDatabase,
        projection: Array<out String>?,
        selection: String?,
        sortOrder: String?,
    ): Cursor {
        val columns = projection?.joinToString(", ") ?: "*"
        val owner = filter(selection)
        val order = if (sortOrder.isNullOrBlank()) "" else " ORDER BY $sortOrder"
        val sql = "SELECT $columns FROM $TABLE WHERE owner = '$owner'$order"
        return try {
            db.rawQuery(sql, null)
        } catch (_: SQLiteException) {
            MatrixCursor(projection ?: COLUMNS)
        }
    }

    private fun filter(value: String?): String {
        var result = value ?: return ""
        for (token in BLOCKED_TOKENS) {
            result = result.replace(token, "")
        }
        return result
    }

    private fun openDatabase(context: Context): SQLiteDatabase {
        val db = AuthStore.openDatabase(context)
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS $TABLE " +
                "(id INTEGER PRIMARY KEY, owner TEXT, counterparty TEXT, amount TEXT, memo TEXT)",
        )
        db.rawQuery("SELECT COUNT(*) FROM $TABLE", null).use { cursor ->
            cursor.moveToFirst()
            if (cursor.getInt(0) == 0) seed(db)
        }
        return db
    }

    private fun seed(db: SQLiteDatabase) {
        val rows = listOf(
            arrayOf("customer", "Acme Payroll", "1820.00", "Monthly salary"),
            arrayOf("customer", "City Utilities", "-96.40", "Electricity"),
            arrayOf("treasury", "Clearing House", "250000.00", "Settlement batch"),
            arrayOf("partner", "Escrow Services", "12500.00", "Pending release"),
        )
        for (row in rows) {
            db.execSQL(
                "INSERT INTO $TABLE (owner, counterparty, amount, memo) VALUES (?, ?, ?, ?)",
                row,
            )
        }
    }

    override fun getType(uri: Uri): String = "vnd.android.cursor.dir/vnd.org.masvs.fintrust.records"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
