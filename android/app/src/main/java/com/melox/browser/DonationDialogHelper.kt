package com.melox.browser

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast

object DonationDialogHelper {
    private const val PREFS_NAME = "melox_donation_prefs"
    private const val KEY_FIRST_LAUNCH = "first_launch_ts"
    private const val KEY_LAST_SHOWN = "last_shown_ts"

    private const val ONE_DAY_MS = 24L * 60L * 60L * 1000L
    private const val ONE_MONTH_MS = 30L * 24L * 60L * 60L * 1000L

    private const val UPI_ID = "mryuvi83@nyes"
    private const val PAYEE_NAME = "Yuvraj Singh"

    fun maybeShow(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return

        val prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val firstLaunch = prefs.getLong(KEY_FIRST_LAUNCH, 0L)

        if (firstLaunch == 0L) {
            prefs.edit().putLong(KEY_FIRST_LAUNCH, now).apply()
            return
        }

        val lastShown = prefs.getLong(KEY_LAST_SHOWN, 0L)
        val shouldShow = if (lastShown == 0L) {
            now - firstLaunch >= ONE_DAY_MS
        } else {
            now - lastShown >= ONE_MONTH_MS
        }

        if (!shouldShow) return

        prefs.edit().putLong(KEY_LAST_SHOWN, now).apply()
        show(activity)
    }

    fun show(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return

        val view = LayoutInflater.from(activity).inflate(R.layout.dialog_donation, null)
        val etAmount = view.findViewById<EditText>(R.id.etAmount)
        val btnDonate = view.findViewById<Button>(R.id.btnDonateNow)
        val btnSkip = view.findViewById<Button>(R.id.btnSkipDonation)

        val chips = listOf(
            29 to view.findViewById<TextView>(R.id.chip29),
            49 to view.findViewById<TextView>(R.id.chip49),
            99 to view.findViewById<TextView>(R.id.chip99),
            199 to view.findViewById<TextView>(R.id.chip199)
        )

        fun updateChipSelection(selectedAmount: Int?) {
            for ((amt, tv) in chips) {
                if (amt == selectedAmount) {
                    tv.setBackgroundResource(R.drawable.bg_chip_selected)
                    tv.setTextColor(Color.parseColor("#09090B"))
                } else {
                    tv.setBackgroundResource(R.drawable.bg_chip_default)
                    tv.setTextColor(Color.parseColor("#F4F4F5"))
                }
            }
        }

        for ((amt, tv) in chips) {
            tv.setOnClickListener {
                etAmount.setText(amt.toString())
                etAmount.setSelection(etAmount.text.length)
                updateChipSelection(amt)
            }
        }

        etAmount.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val parsed = s?.toString()?.trim()?.toIntOrNull()
                updateChipSelection(parsed)
                btnDonate.text = if (parsed != null && parsed > 0) {
                    "Pay ₹$parsed via UPI App"
                } else {
                    "Enter amount to Donate"
                }
            }
        })

        val dialog = AlertDialog.Builder(activity)
            .setView(view)
            .setCancelable(true)
            .create()

        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        btnDonate.setOnClickListener {
            val amount = etAmount.text.toString().trim().toIntOrNull()
            if (amount == null || amount <= 0) {
                Toast.makeText(activity, "Please enter a valid amount", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val upiUri = Uri.Builder()
                .scheme("upi")
                .authority("pay")
                .appendQueryParameter("pa", UPI_ID)
                .appendQueryParameter("pn", PAYEE_NAME)
                .appendQueryParameter("am", amount.toString())
                .appendQueryParameter("cu", "INR")
                .appendQueryParameter("tn", "Support Melox Player")
                .build()

            val intent = Intent(Intent.ACTION_VIEW, upiUri)
            try {
                activity.startActivity(Intent.createChooser(intent, "Pay ₹$amount via UPI"))
                dialog.dismiss()
            } catch (_: Exception) {
                Toast.makeText(
                    activity,
                    "No UPI app found. You can scan the QR or pay to $UPI_ID",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        btnSkip.setOnClickListener {
            dialog.dismiss()
        }

        dialog.show()
    }
}
