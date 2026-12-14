package eu.kanade.tachiyomi.ui.reader.viewer.pager

import android.graphics.PointF
import android.util.Log
import android.view.Gravity
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.view.isVisible
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import com.example.data.reader.WebtoonPageCache
import com.example.reader.MangaTranslateRuntime
import com.example.reader.TLBox
import com.example.reader.TranslationOverlayView
import eu.kanade.tachiyomi.ui.reader.viewer.ReaderPageImageView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val TL_RETRY_MS = longArrayOf(5_000L, 15_000L, 30_000L, 60_000L, 120_000L)

/**
 * View of the ViewPager that contains one page of a chapter (ported from chimahon's
 * PagerPageHolder, minus OCR / panel navigation / dual-page merging). Downloads the page's bytes
 * once to the on-device cache file (single-flighted with the reader's preload loop via
 * [WebtoonPageCache]), then hands the file to the [ReaderPageImageView] which region-decodes only
 * the visible slice from disk — never a giant full-resolution bitmap in memory. While
 * downloading/decoding a progress container keeps the view centered; failures show a retry button.
 */
class PagerPageHolder(
    context: android.content.Context,
    private val viewer: PagerViewer,
    val page: PagerPage,
) : ReaderPageImageView(context) {

    /** Loading progress bar (indeterminate). */
    private val progressBar: ProgressBar

    /** Progress container, centered over the page. */
    private val progressContainer: FrameLayout

    /** Error layout to show when the image fails to load. */
    private var errorLayout: LinearLayout? = null

    private val scope = MainScope()

    /** Page-translation overlay state (see [bindTranslation]). */
    private var tlJob: Job? = null
    private var tlPageKey: String? = null
    private var tlImgW: Int = 0
    private var tlImgH: Int = 0
    private var tlOverlay: TranslationOverlayView? = null
    private var tlFile: java.io.File? = null
    private var tlBadge: TextView? = null

    /** Re-runs the overlay when the translate switch flips (no scroll needed). */
    private val tlRefreshListener: () -> Unit = {
        post {
            refreshTranslation()
            postDelayed({
                if (tlOverlay == null && MangaTranslateRuntime.settings.enabled) refreshTranslation()
            }, 600)
        }
    }

    /** Job for loading the page. */
    private var loadJob: Job? = null

    /** Pending automatic reload after a failure (cancelled on load/recycle). */
    private var autoRetryJob: Job? = null

    /** Automatic attempts used for the current page (manual retry resets to 0). */
    private var autoAttempts = 0

    init {
        progressContainer = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
        }
        addView(progressContainer)
        progressBar = ProgressBar(context)
        progressContainer.addView(
            progressBar,
            FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER),
        )

        MangaTranslateRuntime.addListener(tlRefreshListener)

        onImageLoaded = { onImageDecoded() }
        onImageLoadError = { setError() }
        onScaleChanged = { viewer.onZoom?.invoke() }

        load()
    }

    /** (Re)loads the page — used on creation and for the retry button. */
    fun load() {
        loadJob?.cancel()
        autoRetryJob?.cancel()
        autoAttempts = 0
        removeErrorLayout()
        progressContainer.isVisible = true
        loadJob = scope.launch {
            try {
                val file = viewer.loadPage(page)
                // Everything the render needs (dims, animated, tall) comes from cached metadata —
                // no bounds decode, no header read on the main thread.
                val meta = WebtoonPageCache.meta(page.desc, viewer.cacheDir)
                var iw = meta?.width ?: 0
                var ih = meta?.height ?: 0
                if ((iw <= 0 || ih <= 0) && file.exists() && file.length() > 0) {
                    val d = WebtoonPageCache.dimensions(page.desc, viewer.cacheDir)
                    if (d != null) {
                        iw = d.first
                        ih = d.second
                    }
                }
                decodeWidthPx = viewer.decodeWidth
                setImage(
                    file,
                    meta?.isAnimated == true,
                    viewer.config.readerPageConfig().copy(isTallImage = meta?.isTall),
                )
                colorFilter = viewer.colorFilter
                bindTranslation(page.desc.imageUrl, file, iw, ih)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                setError()
            }
        }
    }

    /** Re-runs the bind with the current viewer config (a render setting changed). */
    fun reload() {
        load()
    }

    /** Called when the view is recycled by the pager. */
    fun onRecycled() {
        MangaTranslateRuntime.removeListener(tlRefreshListener)
        loadJob?.cancel()
        autoRetryJob?.cancel()
        loadJob = null
        removeErrorLayout()
        cancelTranslation()
        super.recycle()
        progressContainer.isVisible = true
    }

    /** Called when the image is decoded and going to be displayed. */
    private fun onImageDecoded() {
        progressContainer.isVisible = false
        removeErrorLayout()
    }

    /** Called when the page has an error. */
    private fun setError() {
        progressContainer.isVisible = false
        if (errorLayout == null) {
            errorLayout = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                val msg = TextView(context).apply {
                    text = "Couldn't load page"
                    textSize = 14f
                    setTextColor(viewer.textColor)
                }
                addView(msg)
                val retry = Button(context).apply {
                    text = "Retry"
                    setOnClickListener { autoAttempts = 0; load() }
                }
                addView(retry, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(12) })
            }
            addView(errorLayout)
        }
        scheduleAutoRetry()
    }

    /**
     * Reloads a failed page automatically (up to [MAX_AUTO_RETRIES] attempts with growing
     * backoff). Stops early as soon as a load succeeds; the manual Retry button still works
     * afterwards and resets the budget.
     */
    private fun scheduleAutoRetry() {
        if (autoAttempts >= MAX_AUTO_RETRIES) return
        autoRetryJob?.cancel()
        autoRetryJob = scope.launch {
            delay(700L * (autoAttempts + 1))
            if (errorLayout != null) {
                val n = autoAttempts + 1
                load()
                autoAttempts = n
            }
        }
    }

    companion object {
        /** Automatic reload attempts per page before giving up (manual retry resets). */
        const val MAX_AUTO_RETRIES = 10
    }

    /** Removes the error layout from the holder, if found. */
    private fun removeErrorLayout() {
        errorLayout?.let {
            removeView(it)
            errorLayout = null
        }
    }

    private fun dp(value: Int): Int =
        (value * android.content.res.Resources.getSystem().displayMetrics.density).toInt()

    /** Starts (or clears) the translation overlay for the just-loaded page. */
    private fun bindTranslation(pageKey: String, file: java.io.File, imgW: Int, imgH: Int, retry: Int = 0) {
        tlJob?.cancel()
        tlJob = null
        tlOverlay?.let { removeView(it) }
        tlOverlay = null
        tlBadge?.let { removeView(it) }
        tlBadge = null
        tlPageKey = pageKey
        tlFile = file
        tlImgW = imgW
        tlImgH = imgH
        if (!MangaTranslateRuntime.settings.enabled || imgW <= 0 || imgH <= 0) return
        val badge = TextView(context).apply {
            text = "Translating…"
            textSize = 12f
            setTextColor(0xFFF3F5FA.toInt())
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(34, 14, 34, 14)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xD8121520.toInt())
                cornerRadius = 48f
                setStroke(2, 0x38FFFFFF)
            }
        }
        badge.layoutParams = FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            topMargin = 28
        }
        addView(badge)
        tlBadge = badge
        postDelayed({ if (tlBadge === badge) { removeView(badge); if (tlBadge === badge) tlBadge = null } }, 300000)
        tlJob = scope.launch {
            fun paintOverlay(boxes: List<TLBox>) {
                if (tlPageKey != pageKey || boxes.isEmpty()) return
                val ov = tlOverlay ?: TranslationOverlayView(context).also { created ->
                    created.layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                    addView(created)
                    tlOverlay = created
                    tlBadge?.bringToFront()
                }
                ov.setContent(imgW.toFloat(), imgH.toFloat(), boxes, ::locateTranslationPoint)
            }
            val res = MangaTranslateRuntime.translatePage(
                pageKey,
                file,
                imgW,
                imgH,
                onStatus = { s ->
                    if (tlPageKey == pageKey && tlBadge === badge) badge.post {
                        if (tlPageKey == pageKey && tlBadge === badge) badge.text = s
                    }
                },
                onPartial = { partial ->
                    val usable = partial.filter { it.trans.isNotBlank() }
                    if (usable.isNotEmpty()) {
                        post { paintOverlay(usable) }
                    }
                },
            )
            if (tlPageKey != pageKey) return@launch
            val list = res.boxes.filter { it.trans.isNotBlank() }
            Log.d("Manga", "tl-hold pager retry=" + retry + " status=" + res.status.name + " boxes=" + list.size + " note=" + res.note)
            if (list.isEmpty()) {
                if (res.status == MangaTranslateRuntime.TLStatus.ALREADY_TARGET || res.status == MangaTranslateRuntime.TLStatus.BLANK_PAGE) {
                    if (tlBadge === badge) {
                        badge.post { if (tlBadge === badge && tlPageKey == pageKey) badge.text = res.note.ifBlank { "Nothing to translate" } }
                        delay(2500)
                        if (tlBadge === badge && tlPageKey == pageKey) { removeView(badge); tlBadge = null }
                    }
                    return@launch
                }
                if (retry < TL_RETRY_MS.size && MangaTranslateRuntime.settings.enabled) {
                    delay(TL_RETRY_MS[retry])
                    if (tlPageKey == pageKey && MangaTranslateRuntime.settings.enabled) {
                        bindTranslation(pageKey, file, imgW, imgH, retry + 1)
                    } else if (tlBadge === badge) { removeView(badge); tlBadge = null }
                } else if (tlPageKey == pageKey && MangaTranslateRuntime.settings.enabled && tlBadge === badge) {
                    badge.text = "Translation failed — tap to retry"
                    badge.isClickable = true
                    badge.setOnClickListener { bindTranslation(pageKey, file, imgW, imgH, 0) }
                } else if (tlBadge === badge) { removeView(badge); tlBadge = null }
                return@launch
            }
            if (tlBadge === badge) { removeView(badge); tlBadge = null }
            paintOverlay(list)
        }
    }

    private fun cancelTranslation() {
        tlJob?.cancel()
        tlJob = null
        tlPageKey = null
        tlFile = null
        tlOverlay?.let { removeView(it) }
        tlOverlay = null
        tlBadge?.let { removeView(it) }
        tlBadge = null
    }

    /** Settings changed (toggle on/off): redo the open page in place. */
    fun refreshTranslation() {
        val key = tlPageKey
        val f = tlFile
        if (key == null || f == null || !f.exists() || tlImgW <= 0 || tlImgH <= 0) {
            if (!MangaTranslateRuntime.settings.enabled) cancelTranslation()
            return
        }
        bindTranslation(key, f, tlImgW, tlImgH)
    }

    /** Full-image pixel -> this view pixel, for the translation overlay. */
    private fun locateTranslationPoint(px: Float, py: Float): PointF? {
        val iv = getImageView() ?: return null
        return try {
            when {
                iv is SubsamplingScaleImageView && iv.sWidth > 0 -> {
                    val p = PointF()
                    iv.sourceToViewCoord(px, py, p)
                    PointF(p.x + iv.left, p.y + iv.top)
                }
                iv is ImageView -> {
                    val d = iv.drawable ?: return null
                    val dw = d.intrinsicWidth
                    if (dw <= 0 || tlImgW <= 0) return null
                    val sc = dw.toFloat() / tlImgW
                    val pts = floatArrayOf(px * sc, py * sc)
                    iv.imageMatrix.mapPoints(pts)
                    PointF(pts[0] + iv.left, pts[1] + iv.top)
                }
                else -> {
                    if (tlImgW <= 0 || tlImgH <= 0) return null
                    PointF(iv.left + px / tlImgW * iv.width, iv.top + py / tlImgH * iv.height)
                }
            }
        } catch (e: Exception) {
            null
        }
    }
}
