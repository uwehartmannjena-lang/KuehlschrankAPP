// FIX: Sicherer Koppel-Ablauf für den vertrauenswürdigen Quick-Share-Sync integriert
package com.example.myapplication.data

import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.CompanionDeviceManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class QuickSharePairingActivity : ComponentActivity() {
    private val trustStore by lazy { TrustedQuickShareStore(this) }
    private val companionCoordinator by lazy { CompanionSyncCoordinator(this) }

    private lateinit var pairingCodeView: TextView
    private lateinit var receivedCodeInput: EditText

    private val associationLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode != RESULT_OK || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@registerForActivityResult

        val association = result.data?.getParcelableExtra(
            CompanionDeviceManager.EXTRA_ASSOCIATION,
            AssociationInfo::class.java
        ) ?: return@registerForActivityResult

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            companionCoordinator.startObservingAssociation(association.id)
        }
        Toast.makeText(this, "Gerät als bekannt registriert.", Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Kühlschrank-Sync koppeln"

        val padding = (24 * resources.displayMetrics.density).toInt()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(padding, padding, padding, padding)
        }

        container.addView(TextView(this).apply {
            text = "Geräte sicher koppeln"
            textSize = 22f
        })
        container.addView(TextView(this).apply {
            text = "Der Sync überträgt Daten erst nach dem Koppel-Code und einem gegenseitig bestätigten Sicherheits-Handshake."
            setPadding(0, padding / 2, 0, padding / 2)
        })

        pairingCodeView = TextView(this).apply {
            text = "Noch kein Koppel-Code erzeugt"
            setTextIsSelectable(true)
        }
        container.addView(pairingCodeView)

        container.addView(Button(this).apply {
            text = "Koppel-Code erzeugen"
            setOnClickListener {
                pairingCodeView.text = trustStore.createPairingCode()
                startTrustedSync()
            }
        })

        receivedCodeInput = EditText(this).apply {
            hint = "Koppel-Code des anderen Geräts"
            minLines = 2
        }
        container.addView(
            receivedCodeInput,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        container.addView(Button(this).apply {
            text = "Koppel-Code übernehmen"
            setOnClickListener {
                if (trustStore.importPairingCode(receivedCodeInput.text.toString())) {
                    startTrustedSync()
                    Toast.makeText(this@QuickSharePairingActivity, "Code gespeichert. Jetzt das Gerät auswählen.", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this@QuickSharePairingActivity, "Ungültiger Koppel-Code.", Toast.LENGTH_SHORT).show()
                }
            }
        })

        container.addView(Button(this).apply {
            text = "Bekanntes Gerät im System auswählen"
            setOnClickListener { requestCompanionAssociation() }
        })

        setContentView(container)
    }

    private fun startTrustedSync() {
        try {
            androidx.core.content.ContextCompat.startForegroundService(this, Intent(this, QuickShareSyncService::class.java))
        } catch (e: SecurityException) {
            com.example.myapplication.AppLogger.log(com.example.myapplication.AppLogger.Level.ERROR, com.example.myapplication.AppLogger.Category.DB, "QuickShare-Pairing Start fehlgeschlagen (SecurityException)")
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is android.app.ForegroundServiceStartNotAllowedException) {
                com.example.myapplication.AppLogger.log(com.example.myapplication.AppLogger.Level.WARN, com.example.myapplication.AppLogger.Category.DB, "QuickShare-Pairing Foreground-Start blockiert")
            } else {
                com.example.myapplication.AppLogger.log(com.example.myapplication.AppLogger.Level.WARN, com.example.myapplication.AppLogger.Category.DB, "QuickShare-Pairing Start fehlgeschlagen (${e.javaClass.simpleName})")
            }
        }
    }

    private fun requestCompanionAssociation() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val request = AssociationRequest.Builder()
            .setSingleDevice(false)
            .build()
        getSystemService(CompanionDeviceManager::class.java).associate(
            request,
            object : CompanionDeviceManager.Callback() {
                override fun onAssociationPending(intentSender: android.content.IntentSender) {
                    associationLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                }

                override fun onFailure(error: CharSequence?) {
                    Toast.makeText(
                        this@QuickSharePairingActivity,
                        error ?: "Geräteauswahl fehlgeschlagen.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            },
            null
        )
    }
}
