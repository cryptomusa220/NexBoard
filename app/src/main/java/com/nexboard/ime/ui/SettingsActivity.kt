package com.nexboard.ime.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.nexboard.ime.ai.GeminiVoiceClient
import com.nexboard.ime.databinding.ActivitySettingsBinding
import com.nexboard.ime.learning.PersonalLexiconDb
import com.nexboard.ime.learning.ProfileBackupManager
import com.nexboard.ime.prefs.KeyboardPrefs
import com.nexboard.ime.theme.KeyboardTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: KeyboardPrefs
    private lateinit var lexiconDb: PersonalLexiconDb
    private val geminiClient = GeminiVoiceClient()
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val msg = if (granted) "✅ মাইক্রোফোন পারমিশন চালু হয়েছে" else "❌ মাইক্রোফোন পারমিশন দেওয়া হয়নি"
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        updateMicButtonState()
    }

    private val exportProfileLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            val json = ProfileBackupManager.exportToJson(prefs, lexiconDb)
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            }
            Toast.makeText(this, "✅ প্রোফাইল ব্যাকআপ সেভ হয়েছে!", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "❌ Export ব্যর্থ: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    private val importProfileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            val json = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: throw IllegalStateException("Empty file")
            val (wordsCount, bigramsCount) = ProfileBackupManager.importFromJson(json, prefs, lexiconDb)
            loadUiValues()
            Toast.makeText(
                this,
                "✅ ইমপোর্ট সফল! ($wordsCount শব্দ, $bigramsCount ফ্রেজ লোড হয়েছে)",
                Toast.LENGTH_LONG
            ).show()
        } catch (e: Exception) {
            Toast.makeText(this, "❌ Import ব্যর্থ: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = KeyboardPrefs(this)
        lexiconDb = PersonalLexiconDb(this)

        setupSetupButtons()
        setupGeminiSection()
        setupInstructionsSection()
        setupBackupSection()
        setupThemeAndTypingSection()
        loadUiValues()
    }

    override fun onResume() {
        super.onResume()
        updateLearnedStats()
        updateMicButtonState()
    }

    override fun onDestroy() {
        uiScope.cancel()
        lexiconDb.close()
        super.onDestroy()
    }

    private fun setupSetupButtons() {
        binding.btnEnableKeyboard.setOnClickListener {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        binding.btnSelectKeyboard.setOnClickListener {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        }
        binding.btnMicPermission.setOnClickListener {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun updateMicButtonState() {
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        binding.btnMicPermission.text = if (granted) {
            "✅ Microphone Permission Granted"
        } else {
            "Grant Microphone Permission (AI Voice-এর জন্য)"
        }
    }

    private fun setupGeminiSection() {
        val modelAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            KeyboardPrefs.MODEL_PRESETS
        )
        binding.spinnerPrimaryModel.adapter = modelAdapter
        binding.spinnerBackupModel.adapter = modelAdapter

        binding.spinnerPrimaryModel.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                val isCustom = KeyboardPrefs.MODEL_PRESETS[pos] == "Custom..."
                binding.etCustomPrimaryModel.visibility = if (isCustom) View.VISIBLE else View.GONE
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        binding.spinnerBackupModel.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                val isCustom = KeyboardPrefs.MODEL_PRESETS[pos] == "Custom..."
                binding.etCustomBackupModel.visibility = if (isCustom) View.VISIBLE else View.GONE
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        // Save & Instant Test API Key
        binding.btnSaveTestApiKey.setOnClickListener {
            val key = binding.etApiKey.text?.toString()?.trim().orEmpty()
            prefs.apiKey = key
            saveSelectedModels(showToast = false)

            binding.tvApiTestStatus.text = "⏳ API Key টেস্ট হচ্ছে..."
            binding.btnSaveTestApiKey.isEnabled = false

            uiScope.launch {
                val result = geminiClient.testApiKey(key, prefs.primaryModel, prefs.backupModel)
                binding.tvApiTestStatus.text = result.message
                binding.btnSaveTestApiKey.isEnabled = true
            }
        }

        binding.btnSaveModels.setOnClickListener {
            saveSelectedModels(showToast = true)
        }
    }

    private fun saveSelectedModels(showToast: Boolean) {
        val primaryChoice = KeyboardPrefs.MODEL_PRESETS[binding.spinnerPrimaryModel.selectedItemPosition]
        val backupChoice = KeyboardPrefs.MODEL_PRESETS[binding.spinnerBackupModel.selectedItemPosition]

        prefs.primaryModel = if (primaryChoice == "Custom...") {
            binding.etCustomPrimaryModel.text.toString().trim().ifEmpty { KeyboardPrefs.DEFAULT_PRIMARY_MODEL }
        } else {
            primaryChoice
        }

        prefs.backupModel = if (backupChoice == "Custom...") {
            binding.etCustomBackupModel.text.toString().trim().ifEmpty { KeyboardPrefs.DEFAULT_BACKUP_MODEL }
        } else {
            backupChoice
        }

        if (showToast) {
            Toast.makeText(
                this,
                "✅ Primary: ${prefs.primaryModel} | Backup: ${prefs.backupModel}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun setupInstructionsSection() {
        binding.btnSaveInstructions.setOnClickListener {
            prefs.writingInstructions = binding.etWritingInstructions.text?.toString().orEmpty()
            Toast.makeText(this, "✅ Writing Instructions সেভ হয়েছে", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupBackupSection() {
        binding.btnExportProfile.setOnClickListener {
            exportProfileLauncher.launch("nexboard_profile.json")
        }
        binding.btnImportProfile.setOnClickListener {
            importProfileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }
        binding.btnClearLearned.setOnClickListener {
            lexiconDb.clearAll()
            updateLearnedStats()
            Toast.makeText(this, "শেখা শব্দগুলো মুছে ফেলা হয়েছে", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupThemeAndTypingSection() {
        val themeNames = KeyboardTheme.ALL.map { it.displayName }
        binding.spinnerTheme.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            themeNames
        )
        binding.spinnerTheme.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                prefs.themeId = KeyboardTheme.ALL[pos].id
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        binding.switchNumberRow.setOnCheckedChangeListener { _, checked -> prefs.showNumberRow = checked }
        binding.switchHaptic.setOnCheckedChangeListener { _, checked -> prefs.hapticEnabled = checked }
        binding.switchAutoLearn.setOnCheckedChangeListener { _, checked -> prefs.autoLearnEnabled = checked }
    }

    private fun loadUiValues() {
        binding.etApiKey.setText(prefs.apiKey)
        binding.etWritingInstructions.setText(prefs.writingInstructions)

        // Primary Model
        val pIdx = KeyboardPrefs.MODEL_PRESETS.indexOf(prefs.primaryModel)
        if (pIdx >= 0) {
            binding.spinnerPrimaryModel.setSelection(pIdx)
        } else {
            binding.spinnerPrimaryModel.setSelection(KeyboardPrefs.MODEL_PRESETS.lastIndex)
            binding.etCustomPrimaryModel.setText(prefs.primaryModel)
            binding.etCustomPrimaryModel.visibility = View.VISIBLE
        }

        // Backup Model
        val bIdx = KeyboardPrefs.MODEL_PRESETS.indexOf(prefs.backupModel)
        if (bIdx >= 0) {
            binding.spinnerBackupModel.setSelection(bIdx)
        } else {
            binding.spinnerBackupModel.setSelection(KeyboardPrefs.MODEL_PRESETS.lastIndex)
            binding.etCustomBackupModel.setText(prefs.backupModel)
            binding.etCustomBackupModel.visibility = View.VISIBLE
        }

        val tIdx = KeyboardTheme.ALL.indexOfFirst { it.id == prefs.themeId }.coerceAtLeast(0)
        binding.spinnerTheme.setSelection(tIdx)

        binding.switchNumberRow.isChecked = prefs.showNumberRow
        binding.switchHaptic.isChecked = prefs.hapticEnabled
        binding.switchAutoLearn.isChecked = prefs.autoLearnEnabled

        updateLearnedStats()
    }

    private fun updateLearnedStats() {
        val (words, bigrams) = lexiconDb.getCounts()
        binding.tvLearnedStats.text = "শেখা শব্দ: $words | ফ্রেজ (Next-word): $bigrams"
    }
}
