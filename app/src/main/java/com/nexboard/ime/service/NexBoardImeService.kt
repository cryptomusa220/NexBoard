package com.nexboard.ime.service

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.GridView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.nexboard.ime.R
import com.nexboard.ime.ai.AudioWavRecorder
import com.nexboard.ime.ai.GeminiVoiceClient
import com.nexboard.ime.clipboard.ClipboardHistoryManager
import com.nexboard.ime.learning.PersonalLexiconDb
import com.nexboard.ime.phonetic.BanglaPhoneticEngine
import com.nexboard.ime.prefs.KeyboardPrefs
import com.nexboard.ime.prefs.VoiceTargetLanguage
import com.nexboard.ime.theme.KeyboardTheme
import com.nexboard.ime.ui.KeyboardView
import com.nexboard.ime.ui.SettingsActivity
import com.nexboard.ime.ui.WaveformView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class NexBoardImeService : InputMethodService(), KeyboardView.OnKeyActionListener {

    private lateinit var prefs: KeyboardPrefs
    private lateinit var lexiconDb: PersonalLexiconDb
    private lateinit var clipboardManager: ClipboardHistoryManager
    private val geminiClient = GeminiVoiceClient()

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val uiHandler = Handler(Looper.getMainLooper())

    private var rootView: View? = null
    private lateinit var keyboardView: KeyboardView
    private lateinit var toolbarRow: LinearLayout
    private lateinit var suggestionStrip: LinearLayout
    private lateinit var suggestionContainer: LinearLayout
    private lateinit var btnLangBadge: TextView

    // Panels
    private lateinit var voicePanel: View
    private lateinit var emojiPanel: View
    private lateinit var clipboardPanel: View

    // Voice panel views
    private lateinit var chipBangla: TextView
    private lateinit var chipBanglish: TextView
    private lateinit var chipEnglish: TextView
    private lateinit var chipVietnamese: TextView
    private lateinit var tvVoiceStatus: TextView
    private lateinit var tvVoiceHint: TextView
    private lateinit var voiceWaveform: WaveformView
    private lateinit var btnVoiceCancel: ImageButton
    private lateinit var btnVoiceConfirm: ImageButton

    private var audioRecorder: AudioWavRecorder? = null
    private var voiceStartMillis: Long = 0L
    private var isVoiceRecording = false
    private var isVoiceProcessing = false

    private val composingBuffer = StringBuilder()
    private var lastCommittedWord: String? = null

    private val timerRunnable = object : Runnable {
        override fun run() {
            if (isVoiceRecording) {
                val sec = ((System.currentTimeMillis() - voiceStartMillis) / 1000L).toInt()
                val mm = sec / 60
                val ss = sec % 60
                tvVoiceStatus.text = String.format("শুনছি... (%02d:%02d)", mm, ss)
                uiHandler.postDelayed(this, 500L)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = KeyboardPrefs(this)
        lexiconDb = PersonalLexiconDb(this)
        clipboardManager = ClipboardHistoryManager(this).apply { start() }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopVoiceRecording(discard = true)
        clipboardManager.stop()
        serviceScope.cancel()
    }

    override fun onCreateInputView(): View {
        val view = LayoutInflater.from(this).inflate(R.layout.keyboard_root, null)
        rootView = view

        keyboardView = view.findViewById(R.id.keyboardView)
        toolbarRow = view.findViewById(R.id.toolbarRow)
        suggestionStrip = view.findViewById(R.id.suggestionStrip)
        suggestionContainer = view.findViewById(R.id.suggestionContainer)
        btnLangBadge = view.findViewById(R.id.btnLangBadge)

        voicePanel = view.findViewById(R.id.voicePanel)
        emojiPanel = view.findViewById(R.id.emojiPanel)
        clipboardPanel = view.findViewById(R.id.clipboardPanel)

        keyboardView.listener = this

        // Toolbar buttons
        view.findViewById<ImageButton>(R.id.btnEmoji).setOnClickListener { showEmojiPanel() }
        view.findViewById<ImageButton>(R.id.btnClipboard).setOnClickListener { showClipboardPanel() }
        view.findViewById<ImageButton>(R.id.btnTheme).setOnClickListener { cycleTheme() }
        view.findViewById<ImageButton>(R.id.btnSettings).setOnClickListener { openSettings() }
        view.findViewById<ImageButton>(R.id.btnVoice).setOnClickListener { openVoicePanel() }
        view.findViewById<ImageButton>(R.id.btnSuggestionVoice).setOnClickListener { openVoicePanel() }
        btnLangBadge.setOnClickListener { onSwitchLanguage() }

        setupVoicePanel(view)
        setupEmojiPanel(view)
        setupClipboardPanel(view)

        syncPreferencesAndTheme()
        return view
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        composingBuffer.clear()
        syncPreferencesAndTheme()
        showKeyboardPanel()
        refreshSuggestions()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        stopVoiceRecording(discard = true)
        composingBuffer.clear()
    }

    private fun syncPreferencesAndTheme() {
        val theme = KeyboardTheme.byId(prefs.themeId)
        keyboardView.applyTheme(theme)
        keyboardView.showNumberRow = prefs.showNumberRow
        keyboardView.hapticEnabled = prefs.hapticEnabled
        keyboardView.isBanglaPhonetic = prefs.isBanglaPhoneticMode

        rootView?.let { root ->
            root.setBackgroundColor(theme.keyboardBg)
            root.findViewById<View>(R.id.topStripContainer).setBackgroundColor(theme.topBarBg)
            listOf(
                R.id.btnEmoji, R.id.btnClipboard, R.id.btnTheme,
                R.id.btnSettings, R.id.btnVoice, R.id.btnSuggestionVoice
            ).forEach { id ->
                root.findViewById<ImageButton>(id)?.setColorFilter(theme.iconTint)
            }

            btnLangBadge.text = if (prefs.isBanglaPhoneticMode) "abc→বাং" else "EN"
            btnLangBadge.setTextColor(theme.chipSelectedText)
            btnLangBadge.background = pillDrawable(theme.chipSelectedBg, 16f)

            voicePanel.setBackgroundColor(theme.keyboardBg)
            emojiPanel.setBackgroundColor(theme.keyboardBg)
            clipboardPanel.setBackgroundColor(theme.keyboardBg)
            tvVoiceStatus.setTextColor(theme.keyText)
            tvVoiceHint.setTextColor(theme.subText)
            voiceWaveform.setBarColor(theme.actionKeyBg)
            updateVoiceLanguageChips()
        }
    }

    private fun cycleTheme() {
        prefs.themeId = KeyboardTheme.nextThemeId(prefs.themeId)
        syncPreferencesAndTheme()
    }

    private fun openSettings() {
        val intent = Intent(this, SettingsActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    // -----------------------------------------------------------------------
    // Typing, Bangla Phonetic (abc -> বাংলা), and Auto-Learning Suggestions
    // -----------------------------------------------------------------------

    override fun onTextKey(text: String) {
        val ic = currentInputConnection ?: return
        val isWordChar = text.length == 1 && (text[0].isLetterOrDigit() || text[0] == '\'')

        if (isWordChar) {
            composingBuffer.append(text)
            val displayComposing = if (prefs.isBanglaPhoneticMode) {
                BanglaPhoneticEngine.transliterate(composingBuffer.toString())
            } else {
                composingBuffer.toString()
            }
            ic.setComposingText(displayComposing, 1)
            refreshSuggestions()
        } else {
            commitCurrentComposing(addSpace = false)
            ic.commitText(text, 1)
            refreshSuggestions()
        }
    }

    override fun onBackspace() {
        val ic = currentInputConnection ?: return
        if (composingBuffer.isNotEmpty()) {
            composingBuffer.deleteCharAt(composingBuffer.length - 1)
            if (composingBuffer.isEmpty()) {
                ic.setComposingText("", 1)
            } else {
                val displayComposing = if (prefs.isBanglaPhoneticMode) {
                    BanglaPhoneticEngine.transliterate(composingBuffer.toString())
                } else {
                    composingBuffer.toString()
                }
                ic.setComposingText(displayComposing, 1)
            }
            refreshSuggestions()
        } else {
            ic.deleteSurroundingText(1, 0)
        }
    }

    override fun onSpace() {
        val ic = currentInputConnection ?: return
        if (composingBuffer.isNotEmpty()) {
            commitCurrentComposing(addSpace = true)
        } else {
            ic.commitText(" ", 1)
        }
        refreshSuggestions()
    }

    override fun onEnter() {
        val ic = currentInputConnection ?: return
        commitCurrentComposing(addSpace = false)
        val imeAction = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        if (imeAction != EditorInfo.IME_ACTION_NONE && imeAction != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(imeAction)
        } else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
        refreshSuggestions()
    }

    override fun onSwitchLanguage() {
        commitCurrentComposing(addSpace = false)
        prefs.isBanglaPhoneticMode = !prefs.isBanglaPhoneticMode
        syncPreferencesAndTheme()
        refreshSuggestions()
    }

    private fun commitCurrentComposing(addSpace: Boolean, overrideWord: String? = null) {
        val ic = currentInputConnection ?: return
        if (composingBuffer.isEmpty() && overrideWord == null) return

        val finalWord = overrideWord ?: if (prefs.isBanglaPhoneticMode) {
            BanglaPhoneticEngine.candidates(composingBuffer.toString()).firstOrNull()
                ?: composingBuffer.toString()
        } else {
            composingBuffer.toString()
        }

        ic.commitText(if (addSpace) "$finalWord " else finalWord, 1)

        if (prefs.autoLearnEnabled && finalWord.length >= 2) {
            lexiconDb.recordWord(finalWord, lastCommittedWord)
        }
        lastCommittedWord = finalWord
        composingBuffer.clear()
    }

    private fun refreshSuggestions() {
        val candidates = LinkedHashSet<String>()

        if (composingBuffer.isNotEmpty()) {
            val raw = composingBuffer.toString()
            if (prefs.isBanglaPhoneticMode) {
                val phoneticList = BanglaPhoneticEngine.candidates(raw)
                // Also pull learned Bengali words matching the transliterated prefix
                phoneticList.firstOrNull()?.let { bnPrefix ->
                    candidates.addAll(lexiconDb.suggestByPrefix(bnPrefix, 3))
                }
                candidates.addAll(phoneticList)
            } else {
                candidates.addAll(lexiconDb.suggestByPrefix(raw, 5))
                if (candidates.isEmpty()) candidates.add(raw)
            }
        } else if (!lastCommittedWord.isNullOrEmpty()) {
            // Next-word predictions from user's own writing history
            candidates.addAll(lexiconDb.suggestNextWords(lastCommittedWord!!, 5))
        }

        if (candidates.isEmpty()) {
            suggestionStrip.visibility = View.GONE
            toolbarRow.visibility = View.VISIBLE
            return
        }

        toolbarRow.visibility = View.GONE
        suggestionStrip.visibility = View.VISIBLE
        suggestionContainer.removeAllViews()

        val theme = KeyboardTheme.byId(prefs.themeId)
        val density = resources.displayMetrics.density

        candidates.take(6).forEachIndexed { idx, word ->
            val tv = TextView(this).apply {
                text = word
                textSize = 14.5f
                setTextColor(if (idx == 0) theme.chipSelectedText else theme.keyText)
                gravity = Gravity.CENTER
                val padH = (12 * density).toInt()
                val padV = (5 * density).toInt()
                setPadding(padH, padV, padH, padV)
                background = pillDrawable(if (idx == 0) theme.chipSelectedBg else theme.chipBg, 14f)
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = (6 * density).toInt()
                }
                layoutParams = lp
                setOnClickListener {
                    if (composingBuffer.isNotEmpty()) {
                        commitCurrentComposing(addSpace = true, overrideWord = word)
                    } else {
                        currentInputConnection?.commitText("$word ", 1)
                        if (prefs.autoLearnEnabled) lexiconDb.recordWord(word, lastCommittedWord)
                        lastCommittedWord = word
                    }
                    refreshSuggestions()
                }
            }
            suggestionContainer.addView(tv)
        }
    }

    // -----------------------------------------------------------------------
    // AI Voice Panel (বাংলা, বাংলিশ, English, Tiếng Việt + ✕ / ✓)
    // -----------------------------------------------------------------------

    private fun setupVoicePanel(root: View) {
        chipBangla = root.findViewById(R.id.chipBangla)
        chipBanglish = root.findViewById(R.id.chipBanglish)
        chipEnglish = root.findViewById(R.id.chipEnglish)
        chipVietnamese = root.findViewById(R.id.chipVietnamese)
        tvVoiceStatus = root.findViewById(R.id.tvVoiceStatus)
        tvVoiceHint = root.findViewById(R.id.tvVoiceHint)
        voiceWaveform = root.findViewById(R.id.voiceWaveform)
        btnVoiceCancel = root.findViewById(R.id.btnVoiceCancel)
        btnVoiceConfirm = root.findViewById(R.id.btnVoiceConfirm)

        chipBangla.setOnClickListener { selectVoiceLang(VoiceTargetLanguage.BANGLA) }
        chipBanglish.setOnClickListener { selectVoiceLang(VoiceTargetLanguage.BANGLISH) }
        chipEnglish.setOnClickListener { selectVoiceLang(VoiceTargetLanguage.ENGLISH) }
        chipVietnamese.setOnClickListener { selectVoiceLang(VoiceTargetLanguage.VIETNAMESE) }

        btnVoiceCancel.setOnClickListener {
            stopVoiceRecording(discard = true)
            showKeyboardPanel()
        }

        btnVoiceConfirm.setOnClickListener {
            if (!isVoiceRecording || isVoiceProcessing) return@setOnClickListener
            confirmAndTranscribeVoice()
        }
    }

    private fun selectVoiceLang(lang: VoiceTargetLanguage) {
        prefs.voiceTargetLanguage = lang
        updateVoiceLanguageChips()
        if (isVoiceRecording) {
            tvVoiceHint.text = "${lang.label} সিলেক্ট করা হয়েছে — কথা শেষে ✓ চাপো"
        }
    }

    private fun updateVoiceLanguageChips() {
        val theme = KeyboardTheme.byId(prefs.themeId)
        val selected = prefs.voiceTargetLanguage
        val pairs = listOf(
            chipBangla to VoiceTargetLanguage.BANGLA,
            chipBanglish to VoiceTargetLanguage.BANGLISH,
            chipEnglish to VoiceTargetLanguage.ENGLISH,
            chipVietnamese to VoiceTargetLanguage.VIETNAMESE
        )
        pairs.forEach { (view, lang) ->
            val active = (lang == selected)
            view.setTextColor(if (active) theme.chipSelectedText else theme.chipText)
            view.background = pillDrawable(if (active) theme.chipSelectedBg else theme.chipBg, 18f)
        }
    }

    private fun openVoicePanel() {
        commitCurrentComposing(addSpace = false)
        keyboardView.visibility = View.GONE
        emojiPanel.visibility = View.GONE
        clipboardPanel.visibility = View.GONE
        voicePanel.visibility = View.VISIBLE
        updateVoiceLanguageChips()

        val hasMic = ContextCompat.checkSelfPermission(
            this, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasMic) {
            tvVoiceStatus.text = "মাইক্রোফোন পারমিশন দরকার"
            tvVoiceHint.text = "সেটিংস ওপেন করে Microphone Permission চালু করো"
            voiceWaveform.reset()
            openSettings()
            return
        }

        if (prefs.apiKey.isBlank()) {
            tvVoiceStatus.text = "Gemini API Key সেট করা নেই"
            tvVoiceHint.text = "সেটিংসে গিয়ে Gemini API Key সেভ করো"
            voiceWaveform.reset()
            return
        }

        startVoiceRecording()
    }

    private fun startVoiceRecording() {
        isVoiceProcessing = false
        voiceWaveform.reset()
        audioRecorder = AudioWavRecorder { amp ->
            voiceWaveform.pushAmplitude(amp)
        }
        val started = audioRecorder?.start() == true
        if (!started) {
            tvVoiceStatus.text = "মাইক্রোফোন চালু করা যায়নি"
            return
        }

        isVoiceRecording = true
        voiceStartMillis = System.currentTimeMillis()
        tvVoiceStatus.text = "শুনছি... (00:00)"
        tvVoiceHint.text = "${prefs.voiceTargetLanguage.label} মোড — কথা শেষে ✓ চাপো"
        uiHandler.removeCallbacks(timerRunnable)
        uiHandler.post(timerRunnable)
    }

    private fun stopVoiceRecording(discard: Boolean): ByteArray {
        isVoiceRecording = false
        uiHandler.removeCallbacks(timerRunnable)
        val wav = if (discard) {
            audioRecorder?.stopAndDiscard()
            ByteArray(0)
        } else {
            audioRecorder?.stopAndGetWav() ?: ByteArray(0)
        }
        audioRecorder = null
        return wav
    }

    private fun confirmAndTranscribeVoice() {
        isVoiceProcessing = true
        val wav = stopVoiceRecording(discard = false)
        val targetLang = prefs.voiceTargetLanguage

        if (wav.size <= 44) {
            tvVoiceStatus.text = "কোনো শব্দ শোনা যায়নি"
            isVoiceProcessing = false
            return
        }

        tvVoiceStatus.text = "${targetLang.label}-এ কনভার্ট হচ্ছে..."
        tvVoiceHint.text = "মডেল: ${prefs.primaryModel}"

        serviceScope.launch {
            val result = geminiClient.transcribeAndConvert(
                apiKey = prefs.apiKey,
                primaryModel = prefs.primaryModel,
                backupModel = prefs.backupModel,
                wavAudio = wav,
                targetLanguage = targetLang,
                writingInstructions = prefs.writingInstructions
            )

            isVoiceProcessing = false
            if (result.success && result.text.isNotBlank()) {
                currentInputConnection?.commitText(result.text + " ", 1)
                if (prefs.autoLearnEnabled) {
                    lexiconDb.recordSentence(result.text)
                }
                showKeyboardPanel()
                refreshSuggestions()
            } else {
                tvVoiceStatus.text = "কনভার্ট ব্যর্থ হয়েছে"
                tvVoiceHint.text = result.error ?: "আবার চেষ্টা করো"
            }
        }
    }

    // -----------------------------------------------------------------------
    // Emoji & Clipboard Panels
    // -----------------------------------------------------------------------

    private fun setupEmojiPanel(root: View) {
        val emojis = listOf(
            "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣",
            "😊", "😇", "🙂", "😉", "😍", "🥰", "😘", "😋",
            "😎", "🤩", "🥳", "🤔", "🤨", "😐", "😑", "🙄",
            "😏", "😣", "😥", "😮", "😴", "😌", "😜", "😭",
            "😤", "😡", "🤯", "😱", "🥶", "🥵", "🥺", "🙏",
            "👍", "👎", "👏", "🙌", "🤝", "✌️", "👌", "💪",
            "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🔥",
            "✨", "🎉", "💯", "✅", "❌", "⚡", "🌟", "🇧🇩"
        )
        val grid = root.findViewById<GridView>(R.id.emojiGrid)
        grid.adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, emojis) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val tv = (convertView as? TextView) ?: TextView(context).apply {
                    gravity = Gravity.CENTER
                    textSize = 22f
                    setPadding(4, 8, 4, 8)
                }
                tv.text = emojis[position]
                return tv
            }
        }
        grid.setOnItemClickListener { _, _, pos, _ ->
            currentInputConnection?.commitText(emojis[pos], 1)
        }
        root.findViewById<TextView>(R.id.btnEmojiBack).setOnClickListener { showKeyboardPanel() }
        root.findViewById<TextView>(R.id.btnEmojiBackspace).setOnClickListener { onBackspace() }
    }

    private fun showEmojiPanel() {
        stopVoiceRecording(discard = true)
        keyboardView.visibility = View.GONE
        voicePanel.visibility = View.GONE
        clipboardPanel.visibility = View.GONE
        emojiPanel.visibility = View.VISIBLE
        val theme = KeyboardTheme.byId(prefs.themeId)
        rootView?.findViewById<TextView>(R.id.btnEmojiBack)?.setTextColor(theme.keyText)
        rootView?.findViewById<TextView>(R.id.btnEmojiBackspace)?.setTextColor(theme.keyText)
    }

    private fun setupClipboardPanel(root: View) {
        root.findViewById<TextView>(R.id.btnClipboardBack).setOnClickListener { showKeyboardPanel() }
        root.findViewById<TextView>(R.id.btnClipboardClear).setOnClickListener {
            clipboardManager.clear()
            populateClipboardList()
        }
    }

    private fun showClipboardPanel() {
        stopVoiceRecording(discard = true)
        clipboardManager.captureCurrent()
        keyboardView.visibility = View.GONE
        voicePanel.visibility = View.GONE
        emojiPanel.visibility = View.GONE
        clipboardPanel.visibility = View.VISIBLE
        populateClipboardList()
    }

    private fun populateClipboardList() {
        val container = rootView?.findViewById<LinearLayout>(R.id.clipboardListContainer) ?: return
        container.removeAllViews()
        val theme = KeyboardTheme.byId(prefs.themeId)
        val density = resources.displayMetrics.density

        rootView?.findViewById<TextView>(R.id.tvClipboardTitle)?.setTextColor(theme.keyText)
        rootView?.findViewById<TextView>(R.id.btnClipboardClear)?.setTextColor(theme.subText)
        rootView?.findViewById<TextView>(R.id.btnClipboardBack)?.setTextColor(theme.actionKeyBg)

        val items = clipboardManager.getItems()
        if (items.isEmpty()) {
            container.addView(TextView(this).apply {
                text = "ক্লিপবোর্ডে এখনো কিছু কপি করা হয়নি"
                setTextColor(theme.subText)
                setPadding(8, 24, 8, 8)
            })
            return
        }

        items.forEach { clipText ->
            val tv = TextView(this).apply {
                text = clipText
                maxLines = 2
                textSize = 13.5f
                setTextColor(theme.keyText)
                val pad = (10 * density).toInt()
                setPadding(pad, pad, pad, pad)
                background = pillDrawable(theme.chipBg, 10f)
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (6 * density).toInt() }
                layoutParams = lp
                setOnClickListener {
                    currentInputConnection?.commitText(clipText, 1)
                    showKeyboardPanel()
                }
            }
            container.addView(tv)
        }
    }

    private fun showKeyboardPanel() {
        voicePanel.visibility = View.GONE
        emojiPanel.visibility = View.GONE
        clipboardPanel.visibility = View.GONE
        keyboardView.visibility = View.VISIBLE
    }

    private fun pillDrawable(color: Int, radiusDp: Float): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = radiusDp * resources.displayMetrics.density
        }
    }
}
