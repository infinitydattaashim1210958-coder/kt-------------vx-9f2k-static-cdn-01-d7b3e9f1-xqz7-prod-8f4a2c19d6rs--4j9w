package com.kyronix.swadhyaa.presentation.audio

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.SeekBar
import android.widget.TextView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.kyronix.swadhyaa.ui.icons.SwadhyayIcons
import kotlinx.coroutines.launch

class MantraAudioPlayerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : LinearLayout(context, attrs, defStyle) {

    private val cGold    = Color.parseColor("#B44C1E")
    private val cIvory   = Color.parseColor("#1C1A16")
    private val cMuted   = Color.parseColor("#635D52")
    private val cSurface = Color.argb(236, 255, 253, 248)
    private val cTrack   = Color.parseColor("#E2DACB")
    private val cError   = Color.parseColor("#B42318")

    private val dm = context.resources.displayMetrics
    private fun dp(v: Number) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), dm).toInt()
    private fun sp(v: Number) = v.toFloat()

    private val vLabel:          TextView
    private val vPlayerRow:      LinearLayout
    private val vPlayBtn:        ImageView
    private val vSeek:           SeekBar
    private val vTime:           TextView
    private val vPlayerLaunchBtn: LinearLayout   // opens ListeningModeActivity directly
    private val vPlayerLaunchIcon: ImageView
    private val vPlayerLaunchLbl:  TextView
    private val vModeBtn:        LinearLayout
    private val vModeIcon:       ImageView
    private val vModeLbl:        TextView
    private val vStatusRow:      LinearLayout
    private val vSpinner:        ProgressBar
    private val vStatus:         TextView

    private var vm: AudioPlayerViewModel? = null
    private var isSeeking = false

    /**
     * Called when Play is tapped and nothing is loaded yet for the mantra
     * currently shown on screen (fresh state, or a different mantra's audio
     * happens to be active in the background). The host screen
     * (ReaderActivity) supplies the current mantra's details and calls
     * [AudioPlayerViewModel.loadMantra] here — this view intentionally has
     * no knowledge of *which* mantra is on screen beyond [currentMantraId].
     */
    var onRequestLoad: (() -> Unit)? = null

    /**
     * The id of the mantra currently shown on the reading screen. Set by the
     * host screen every time the displayed mantra changes. Used to detect
     * when the globally playing/paused track belongs to a DIFFERENT mantra
     * (e.g. Listening Mode still advancing in the background while the user
     * manually browsed elsewhere) so this card shows a fresh Play icon instead of
     * silently mirroring another mantra's progress.
     */
    var currentMantraId: Int? = null

    /**
     * Whether the mantra currently shown has any audio release at all,
     * per the host screen's offline [com.kyronix.swadhyaa.data.remote.MantraAudioResolver]
     * check. Lets the idle state say "no audio for this mantra" up front
     * instead of only discovering it after a tap + loading spinner.
     */
    var audioAvailableForCurrent: Boolean = true
        set(v) { field = v; render(vm?.state?.value ?: MantraPlaybackState.Idle) }

    // ── Layout constants + SeekBar listener ─────────────────────────────────
    // Must be declared here, before init{} — Kotlin initializes class members
    // top-to-bottom, and init{} below references MP/WC/seekListener.
    private val MP = LayoutParams.MATCH_PARENT
    private val WC = LayoutParams.WRAP_CONTENT

    private fun lp(w: Int, h: Int, weight: Float = 0f) = LayoutParams(w, h, weight)

    private val seekListener = object : SeekBar.OnSeekBarChangeListener {
        override fun onStartTrackingTouch(sb: SeekBar) { isSeeking = true }
        override fun onProgressChanged(sb: SeekBar, progress: Int, fromUser: Boolean) {
            if (!fromUser) return
            val dur = (vm?.state?.value?.durationMs ?: 0)
            val pos = (progress.toFloat() / 1000 * dur).toInt()
            vTime.text = "${msStr(pos)} / ${msStr(dur)}"
        }
        override fun onStopTrackingTouch(sb: SeekBar) {
            isSeeking = false
            vm?.seekTo(sb.progress.toFloat() / 1000f)
        }
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(cSurface)
        setPadding(dp(14), dp(10), dp(14), dp(12))

        vLabel = tv("মন্ত্র উচ্চারণ", 10.5f, cMuted).also {
            it.setPadding(0, 0, 0, dp(7))
            addView(it)
        }

        vPlayerRow = row(Gravity.CENTER_VERTICAL).also { addView(it, lp(MP, WC)) }

        vPlayBtn = ImageView(context).apply {
            setImageDrawable(SwadhyayIcons.drawable(SwadhyayIcons.IconKind.PLAY, cGold))
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(9), dp(9), dp(9), dp(9))
            setOnClickListener {
                if (isFreshForThisCard(vm?.state?.value)) onRequestLoad?.invoke()
                else vm?.togglePlayPause()
            }
        }
        vPlayerRow.addView(vPlayBtn, lp(dp(40), dp(40)))

        vSeek = SeekBar(context).apply {
            max = 1000
            thumbTintList              = ColorStateList.valueOf(cGold)
            progressTintList           = ColorStateList.valueOf(cGold)
            progressBackgroundTintList = ColorStateList.valueOf(cTrack)
            setOnSeekBarChangeListener(seekListener)
        }
        vPlayerRow.addView(vSeek, lp(0, WC, 1f).apply { marginStart = dp(6); marginEnd = dp(6) })

        vTime = tv("0:00", 10.5f, cMuted).apply {
            minWidth = dp(60); gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        vPlayerRow.addView(vTime, lp(dp(64), WC))

        vPlayerRow.addView(divider())

        // ── Dedicated "Audio Player" launch button (opens ListeningModeActivity) ──
        vPlayerLaunchBtn = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(2), dp(4), dp(2))
            background = GradientDrawable().apply {
                shape        = GradientDrawable.RECTANGLE
                cornerRadius = dp(10f).toFloat()
                setColor(Color.argb(28, 180, 76, 30))  // subtle terracotta tint
            }
            setOnClickListener {
                // Enable listening mode in service first, then open the UI
                vm?.setListeningMode(true)
                context.startActivity(
                    Intent(context, ListeningModeActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                )
            }
        }
        vPlayerLaunchIcon = ImageView(context).apply {
            setImageDrawable(SwadhyayIcons.drawable(SwadhyayIcons.IconKind.HEADPHONES, cGold))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        vPlayerLaunchLbl  = tv("Audio\nPlayer", 8f, cGold).apply {
            gravity = Gravity.CENTER; maxLines = 2
        }
        vPlayerLaunchBtn.addView(vPlayerLaunchIcon, lp(dp(18), dp(18)))
        vPlayerLaunchBtn.addView(vPlayerLaunchLbl,  lp(WC, WC))
        vPlayerRow.addView(vPlayerLaunchBtn, lp(dp(58), WC).apply { marginStart = dp(2) })

        vPlayerRow.addView(divider())

        // ── Reading / Listening mode toggle button (existing) ──────────────────
        vModeBtn = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(2), 0, dp(2))
            setOnClickListener {
                val svc = vm ?: return@setOnClickListener
                val nowListening = svc.state.value.isListeningMode
                svc.setListeningMode(!nowListening)
                // If enabling listening mode, also open the full player screen
                if (!nowListening) {
                    context.startActivity(
                        Intent(context, ListeningModeActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    )
                }
            }
        }
        vModeIcon = ImageView(context).apply {
            setImageDrawable(SwadhyayIcons.drawable(SwadhyayIcons.IconKind.BOOK, cMuted))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        vModeLbl  = tv("Reading\nMode", 8.5f, cMuted).apply {
            gravity = Gravity.CENTER; maxLines = 2
        }
        vModeBtn.addView(vModeIcon, lp(dp(18), dp(18)))
        vModeBtn.addView(vModeLbl,  lp(WC, WC))
        vPlayerRow.addView(vModeBtn, lp(dp(58), WC))

        vStatusRow = row(Gravity.CENTER_VERTICAL).also {
            it.visibility = GONE
            it.setPadding(0, dp(6), 0, 0)
            addView(it, lp(MP, WC))
        }
        vSpinner = ProgressBar(context, null, android.R.attr.progressBarStyleSmall).apply {
            indeterminateTintList = ColorStateList.valueOf(cGold)
        }
        vStatusRow.addView(vSpinner, lp(dp(20), dp(20)).apply { marginEnd = dp(8) })
        vStatus = tv("", 11f, cMuted)
        vStatusRow.addView(vStatus, lp(0, WC, 1f))
    }

    fun bind(owner: LifecycleOwner, viewModel: AudioPlayerViewModel) {
        vm = viewModel
        owner.lifecycleScope.launch {
            viewModel.state.collect { s -> render(s) }
        }
    }

    private fun render(s: MantraPlaybackState) {
        when (s) {
            MantraPlaybackState.Idle -> {
                if (!audioAvailableForCurrent) {
                    vPlayerRow.visibility = GONE
                    vPlayerLaunchBtn.visibility = GONE
                    showStatus(spinner = false,
                        text  = "এই মন্ত্রের অডিও পাওয়া যায়নি",
                        color = cMuted)
                } else {
                    renderIdleFresh()
                }
            }
            MantraPlaybackState.Loading -> {
                vPlayerRow.visibility = GONE
                vPlayerLaunchBtn.visibility = GONE
                showStatus(spinner = true, text = "লোড হচ্ছে...", color = cMuted)
            }
            is MantraPlaybackState.Playing,
            is MantraPlaybackState.Paused -> {
                if (isFreshForThisCard(s)) { renderIdleFresh(); return }

                vPlayerRow.visibility = VISIBLE
                vPlayerLaunchBtn.visibility = VISIBLE
                hideStatus()

                val playing   = s is MantraPlaybackState.Playing
                val fraction  = s.fraction
                val posMs     = s.positionMs
                val durMs     = s.durationMs
                val listening = s.isListeningMode

                vPlayBtn.setImageDrawable(
                    SwadhyayIcons.drawable(
                        if (playing) SwadhyayIcons.IconKind.PAUSE else SwadhyayIcons.IconKind.PLAY,
                        cGold
                    )
                )

                if (!isSeeking) {
                    vSeek.progress = (fraction * 1000).toInt()
                    vTime.text     = "${msStr(posMs)} / ${msStr(durMs)}"
                }

                if (listening) {
                    vModeIcon.setImageDrawable(SwadhyayIcons.drawable(SwadhyayIcons.IconKind.HEADPHONES, cGold))
                    vModeLbl.text  = "Listening\nMode"
                    vModeLbl.setTextColor(cGold)
                } else {
                    vModeIcon.setImageDrawable(SwadhyayIcons.drawable(SwadhyayIcons.IconKind.BOOK, cMuted))
                    vModeLbl.text  = "Reading\nMode"
                    vModeLbl.setTextColor(cMuted)
                }
            }
            MantraPlaybackState.NotAvailable -> {
                vPlayerRow.visibility = GONE
                vPlayerLaunchBtn.visibility = GONE
                showStatus(spinner = false,
                    text  = "এই মন্ত্রের অডিও পাওয়া যায়নি",
                    color = cMuted)
            }
            is MantraPlaybackState.Error -> {
                vPlayerRow.visibility = GONE
                vPlayerLaunchBtn.visibility = GONE
                showStatus(spinner = false,
                    text  = s.message,
                    color = cError)
            }
        }
    }

    /**
     * Fresh, unplayed Play state for the card currently on screen — used both
     * for true [MantraPlaybackState.Idle] (nothing ever loaded) and for the
     * case where a different mantra's audio is active in the background.
     */
    private fun renderIdleFresh() {
        hideStatus()
        vPlayerRow.visibility       = VISIBLE
        // Show the launch button only when audio is available
        vPlayerLaunchBtn.visibility = if (audioAvailableForCurrent) VISIBLE else GONE
        vPlayBtn.setImageDrawable(SwadhyayIcons.drawable(SwadhyayIcons.IconKind.PLAY, cGold))
        if (!isSeeking) {
            vSeek.progress = 0
            vTime.text = "0:00 / 0:00"
        }
        vModeIcon.setImageDrawable(SwadhyayIcons.drawable(SwadhyayIcons.IconKind.BOOK, cMuted))
        vModeLbl.text  = "Reading\nMode"
        vModeLbl.setTextColor(cMuted)
    }

    /** True when [s] represents "nothing playing for the mantra on screen". */
    private fun isFreshForThisCard(s: MantraPlaybackState?): Boolean {
        if (s == null || s is MantraPlaybackState.Idle) return true
        if (s is MantraPlaybackState.Playing || s is MantraPlaybackState.Paused) {
            val refId = s.currentRef?.mantraId
            return refId != null && currentMantraId != null && refId != currentMantraId
        }
        return false
    }

    private fun showStatus(spinner: Boolean, text: String, color: Int) {
        vStatusRow.visibility = VISIBLE
        vSpinner.visibility   = if (spinner) VISIBLE else GONE
        vStatus.text          = text
        vStatus.setTextColor(color)
    }

    private fun hideStatus() { vStatusRow.visibility = GONE }

    private fun tv(text: String, sizeSp: Float, color: Int) = TextView(context).apply {
        this.text = text
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    }

    private fun row(gravity: Int) = LinearLayout(context).apply {
        orientation  = HORIZONTAL
        this.gravity = gravity
    }

    private fun divider() = android.view.View(context).apply {
        setBackgroundColor(cTrack)
    }.also { lp(dp(1), dp(36)).also { p -> p.marginStart = dp(8); it.layoutParams = p } }

    private fun msStr(ms: Int): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return "%d:%02d".format(s / 60, s % 60)
    }
}
