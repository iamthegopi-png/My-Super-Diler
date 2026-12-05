package com.aura.dialer.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class CallLogEntry(
    val id: Long,
    val name: String?,
    val number: String,
    val normalized: String,
    val type: Int,
    val dateMillis: Long,
    val durationSec: Long,
    val photoUri: String?,
    val simSlotLabel: String?
)

data class ContactEntry(
    val id: Long,
    val name: String,
    val number: String,
    val photoUri: String?,
    val isStarred: Boolean,
    val t9Name: String,
    val normalizedNumber: String
)

data class SimAccountInfo(
    val index: Int,
    val label: String,
    val handle: PhoneAccountHandle
)

object DialerRepository {

    fun toT9(input: String): String = buildString(input.length) {
        for (ch in input.uppercase(Locale.ROOT)) {
            when (ch) {
                'A', 'B', 'C' -> append('2')
                'D', 'E', 'F' -> append('3')
                'G', 'H', 'I' -> append('4')
                'J', 'K', 'L' -> append('5')
                'M', 'N', 'O' -> append('6')
                'P', 'Q', 'R', 'S' -> append('7')
                'T', 'U', 'V' -> append('8')
                'W', 'X', 'Y', 'Z' -> append('9')
                in '0'..'9' -> append(ch)
            }
        }
    }

    fun normalizeNumber(raw: String): String = raw.filter { it.isDigit() || it == '+' }

    @SuppressLint("MissingPermission")
    fun getAvailableSims(context: Context): List<SimAccountInfo> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED
        ) return emptyList()

        return try {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            tm.callCapablePhoneAccounts.mapIndexed { idx, handle ->
                val account = tm.getPhoneAccount(handle)
                val label = account?.label?.toString()?.takeIf { it.isNotBlank() } ?: "SIM ${idx + 1}"
                SimAccountInfo(index = idx, label = label, handle = handle)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun loadContacts(context: Context): List<ContactEntry> = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) return@withContext emptyList()

        val seen = HashSet<String>()
        val contacts = mutableListOf<ContactEntry>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone._ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
            ContactsContract.CommonDataKinds.Phone.STARRED
        )

        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone._ID)
            val nameCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
            val numCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val photoCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
            val starCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.STARRED)

            while (cursor.moveToNext()) {
                val name = cursor.getString(nameCol)?.trim().orEmpty()
                val rawNumber = cursor.getString(numCol)?.trim().orEmpty()
                if (name.isEmpty() || rawNumber.isEmpty()) continue
                val norm = normalizeNumber(rawNumber)
                if (!seen.add("${name.lowercase(Locale.ROOT)}|$norm")) continue

                contacts += ContactEntry(
                    id = cursor.getLong(idCol),
                    name = name,
                    number = rawNumber,
                    photoUri = cursor.getString(photoCol),
                    isStarred = cursor.getInt(starCol) == 1,
                    t9Name = toT9(name),
                    normalizedNumber = norm
                )
            }
        }
        contacts
    }

    suspend fun loadCallLogs(context: Context, contacts: List<ContactEntry>): List<CallLogEntry> =
        withContext(Dispatchers.IO) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG)
                != PackageManager.PERMISSION_GRANTED
            ) return@withContext emptyList()

            val photoLookup = contacts.associateBy { it.normalizedNumber.takeLast(10) }
            val entries = mutableListOf<CallLogEntry>()
            val projection = arrayOf(
                CallLog.Calls._ID,
                CallLog.Calls.CACHED_NAME,
                CallLog.Calls.NUMBER,
                CallLog.Calls.TYPE,
                CallLog.Calls.DATE,
                CallLog.Calls.DURATION,
                CallLog.Calls.CACHED_PHOTO_URI,
                CallLog.Calls.PHONE_ACCOUNT_ID
            )

            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
                val nameCol = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
                val numCol = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val typeCol = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                val durCol = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)
                val photoCol = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_PHOTO_URI)
                val accCol = cursor.getColumnIndexOrThrow(CallLog.Calls.PHONE_ACCOUNT_ID)

                while (cursor.moveToNext() && entries.size < 200) {
                    val number = cursor.getString(numCol)?.takeIf { it.isNotBlank() } ?: "Unknown"
                    val norm = normalizeNumber(number)
                    val matched = photoLookup[norm.takeLast(10)]
                    val cachedName = cursor.getString(nameCol)?.takeIf { it.isNotBlank() } ?: matched?.name
                    val photo = cursor.getString(photoCol) ?: matched?.photoUri
                    val accId = cursor.getString(accCol).orEmpty()
                    val simLabel = when {
                        accId.endsWith("0") || accId.contains("sim1", true) -> "SIM 1"
                        accId.endsWith("1") || accId.contains("sim2", true) -> "SIM 2"
                        else -> null
                    }

                    entries += CallLogEntry(
                        id = cursor.getLong(idCol),
                        name = cachedName,
                        number = number,
                        normalized = norm,
                        type = cursor.getInt(typeCol),
                        dateMillis = cursor.getLong(dateCol),
                        durationSec = cursor.getLong(durCol),
                        photoUri = photo,
                        simSlotLabel = simLabel
                    )
                }
            }
            entries
        }

    fun lookupCallerSync(context: Context, rawNumber: String): Pair<String?, String?> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) return null to null

        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(rawNumber))
        val proj = arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.PHOTO_URI)
        return try {
            context.contentResolver.query(uri, proj, null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) to c.getString(1) else null to null
            } ?: (null to null)
        } catch (_: Exception) {
            null to null
        }
    }

    fun filterT9(contacts: List<ContactEntry>, dialed: String): List<ContactEntry> {
        val clean = dialed.filter { it.isDigit() }
        if (clean.isEmpty()) return emptyList()
        return contacts.asSequence()
            .filter { it.normalizedNumber.contains(clean) || it.t9Name.contains(clean) }
            .take(8)
            .toList()
    }

    fun formatRelativeTime(millis: Long): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = millis }
        val sameDay = now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
        val yesterday = now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR) == 1
        return when {
            sameDay -> SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(millis))
            yesterday -> "Yesterday"
            else -> SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(millis))
        }
    }

    fun formatDuration(seconds: Long): String {
        if (seconds <= 0L) return "0s"
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return when {
            h > 0 -> "${h}h ${m}m"
            m > 0 -> "${m}m ${s}s"
            else -> "${s}s"
        }
    }

    @SuppressLint("MissingPermission")
    fun placeCall(context: Context, number: String, simHandle: PhoneAccountHandle? = null) {
        val clean = number.trim()
        if (clean.isEmpty() || clean == "Unknown") return
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED

        if (hasPerm && simHandle != null) {
            try {
                val tm = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
                val extras = Bundle().apply {
                    putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, simHandle)
                }
                tm.placeCall(Uri.parse("tel:${Uri.encode(clean)}"), extras)
                return
            } catch (_: Exception) {
                // Fallback to Intent below
            }
        }

        val action = if (hasPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:${Uri.encode(clean)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (simHandle != null) putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, simHandle)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to start call", Toast.LENGTH_SHORT).show()
        }
    }

    fun openSms(context: Context, number: String, body: String? = null) {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}")).apply {
            if (!body.isNullOrBlank()) putExtra("sms_body", body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openWhatsApp(context: Context, number: String) {
        val digits = number.filter { it.isDigit() }
        if (digits.isEmpty()) return
        val target = if (digits.length == 10) "91$digits" else digits
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$target")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { Toast.makeText(context, "WhatsApp not installed", Toast.LENGTH_SHORT).show() }
    }

    fun openGoogleMeet(context: Context, number: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("tel:${Uri.encode(number)}")).apply {
            setPackage("com.google.android.apps.tachyon")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { Toast.makeText(context, "Google Meet not available", Toast.LENGTH_SHORT).show() }
    }

    fun copyNumber(context: Context, number: String) {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("Phone Number", number))
        Toast.makeText(context, "Copied $number", Toast.LENGTH_SHORT).show()
    }
}
