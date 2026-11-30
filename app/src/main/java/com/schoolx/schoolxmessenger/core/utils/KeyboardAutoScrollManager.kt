package com.schoolx.schoolxmessenger.core.utils

import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.NestedScrollView
import com.schoolx.schoolxmessenger.R

/**
 * Global Enterprise Keyboard & Auto-Scroll Engine (1:1 Parity with iOS KeyboardManager):
 * 1. Displays a clean iOS-style "Done" accessory bar directly above the soft keyboard
 *    whenever ANY EditText (single-line or multiline) is focused.
 * 2. Configures IME_ACTION_DONE on single-line EditTexts without custom IME actions.
 * 3. Handles edge-to-edge IME WindowInsets on Android 8-15:
 *    - Dynamically expands bottom padding of enclosing NestedScrollView / ScrollView so no
 *      input field or button is ever covered by the keyboard.
 *    - Auto-scrolls to keep the active EditText AND typing cursor visible above the keyboard
 *      as the user types (including multiline text growth).
 * 4. Restores original scroll padding cleanly when the keyboard closes.
 */
object KeyboardAutoScrollManager : Application.ActivityLifecycleCallbacks {

    private const val TAG_BASE_BOTTOM_PADDING = 0x7F0A5001
    private const val TAG_WATCHER_ATTACHED = 0x7F0A5002
    private const val TAG_DONE_BAR_ID = 0x7F0A5003

    private var initialized = false

    fun init(application: Application) {
        if (initialized) return
        initialized = true
        application.registerActivityLifecycleCallbacks(this)
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        activity.window?.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
        )
    }

    override fun onActivityStarted(activity: Activity) {
        attachToActivity(activity)
    }

    override fun onActivityResumed(activity: Activity) {
        attachToActivity(activity)
    }

    override fun onActivityPaused(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}

    private fun attachToActivity(activity: Activity) {
        val contentRoot = activity.findViewById<FrameLayout>(android.R.id.content) ?: return
        if (contentRoot.getTag(TAG_DONE_BAR_ID) != null) return

        val density = activity.resources.displayMetrics.density
        val barHeightPx = (48 * density).toInt()
        val extraClearancePx = (24 * density).toInt()

        // Create crisp keyboard "Done" accessory bar pinned directly above the soft keyboard
        val barContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            elevation = 12 * density
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        }
        val divider = View(activity).apply {
            setBackgroundColor(Color.parseColor("#E2E8F0"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (1 * density).toInt()
            )
        }
        val innerRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            setPadding((16 * density).toInt(), 0, (8 * density).toInt(), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                barHeightPx
            )
        }

        val doneBtn = TextView(activity).apply {
            text = "Done"
            contentDescription = "Done"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(com.schoolx.schoolxmessenger.core.theme.BrandTheme.shift(ContextCompat.getColor(activity, R.color.primary)))
            gravity = Gravity.CENTER
            minWidth = (64 * density).toInt()
            minHeight = barHeightPx
            setPadding((16 * density).toInt(), 0, (16 * density).toInt(), 0)
            isClickable = true
            isFocusable = true
            setOnClickListener {
                hideKeyboard(activity)
            }
        }
        innerRow.addView(doneBtn)
        barContainer.addView(divider)
        barContainer.addView(innerRow)

        contentRoot.addView(barContainer)
        contentRoot.setTag(TAG_DONE_BAR_ID, barContainer)

        var currentImeBottom = 0
        var lastAdjustedScroll: View? = null
        var lastShiftedRoot: View? = null

        fun restoreShiftedRoot() {
            lastShiftedRoot?.let {
                if (it.translationY != 0f) {
                    it.animate().translationY(0f).setDuration(150).start()
                }
            }
            lastShiftedRoot = null
        }

        fun applyScrollPadding(scrollView: View?, imeBottom: Int) {
            if (lastAdjustedScroll != null && lastAdjustedScroll !== scrollView) {
                val prev = lastAdjustedScroll!!
                val prevBase = (prev.getTag(TAG_BASE_BOTTOM_PADDING) as? Int) ?: prev.paddingBottom
                prev.setPadding(prev.paddingLeft, prev.paddingTop, prev.paddingRight, prevBase)
                lastAdjustedScroll = null
            }

            if (scrollView == null) return

            val baseBottom = (scrollView.getTag(TAG_BASE_BOTTOM_PADDING) as? Int)
                ?: scrollView.paddingBottom.also { scrollView.setTag(TAG_BASE_BOTTOM_PADDING, it) }

            if (imeBottom > 0) {
                if (scrollView is ViewGroup) {
                    scrollView.clipToPadding = false
                }
                val neededPadding = maxOf(baseBottom, imeBottom + barHeightPx + extraClearancePx)
                if (scrollView.paddingBottom != neededPadding) {
                    scrollView.setPadding(
                        scrollView.paddingLeft,
                        scrollView.paddingTop,
                        scrollView.paddingRight,
                        neededPadding
                    )
                }
                lastAdjustedScroll = scrollView
            } else {
                if (scrollView.paddingBottom != baseBottom) {
                    scrollView.setPadding(
                        scrollView.paddingLeft,
                        scrollView.paddingTop,
                        scrollView.paddingRight,
                        baseBottom
                    )
                }
                lastAdjustedScroll = null
            }
        }

        fun ensureEditTextVisible(editText: EditText, animateScroll: Boolean = true) {
            if (currentImeBottom <= 0) return
            val scrollParent = findEnclosingScrollView(editText)
            applyScrollPadding(scrollParent, currentImeBottom)

            editText.post {
                if (currentImeBottom <= 0 || !editText.isAttachedToWindow) return@post

                val rootLoc = IntArray(2)
                contentRoot.getLocationInWindow(rootLoc)
                val visibleBottomInWindow = rootLoc[1] + contentRoot.height - currentImeBottom - barHeightPx - (16 * density).toInt()

                val editLoc = IntArray(2)
                editText.getLocationInWindow(editLoc)

                val layout = editText.layout
                val targetBottomInWindow: Int
                val targetTopInWindow: Int
                if (layout != null) {
                    val selEnd = editText.selectionEnd.coerceIn(0, editText.text?.length ?: 0)
                    val line = layout.getLineForOffset(selEnd)
                    val lineTop = layout.getLineTop(line) + editText.totalPaddingTop - editText.scrollY
                    val lineBottom = layout.getLineBottom(line) + editText.totalPaddingTop - editText.scrollY
                    targetTopInWindow = editLoc[1] + lineTop
                    // Keep at least the cursor line + small breathing space above keyboard
                    targetBottomInWindow = editLoc[1] + lineBottom + (12 * density).toInt()
                } else {
                    targetTopInWindow = editLoc[1]
                    targetBottomInWindow = editLoc[1] + editText.height
                }

                if (scrollParent != null) {
                    restoreShiftedRoot()
                    val scrollLoc = IntArray(2)
                    scrollParent.getLocationInWindow(scrollLoc)
                    val visibleTopInWindow = scrollLoc[1] + (16 * density).toInt()

                    val deltaY = when {
                        targetBottomInWindow > visibleBottomInWindow -> targetBottomInWindow - visibleBottomInWindow
                        targetTopInWindow < visibleTopInWindow -> targetTopInWindow - visibleTopInWindow
                        else -> 0
                    }

                    if (deltaY != 0) {
                        when (scrollParent) {
                            is NestedScrollView -> {
                                if (animateScroll) scrollParent.smoothScrollBy(0, deltaY)
                                else scrollParent.scrollBy(0, deltaY)
                            }
                            is ScrollView -> {
                                if (animateScroll) scrollParent.smoothScrollBy(0, deltaY)
                                else scrollParent.scrollBy(0, deltaY)
                            }
                        }
                    }
                } else {
                    // Fixed non-scrollable screen: shift primary root view upward so input is never hidden
                    val primaryChild = (0 until contentRoot.childCount)
                        .map { contentRoot.getChildAt(it) }
                        .firstOrNull { it !== barContainer }
                    if (primaryChild != null) {
                        val currentTranslation = primaryChild.translationY
                        val unshiftedTargetBottom = targetBottomInWindow - currentTranslation
                        val overlap = unshiftedTargetBottom - visibleBottomInWindow
                        if (overlap > 0f) {
                            lastShiftedRoot = primaryChild
                            primaryChild.animate().translationY(-overlap).setDuration(150).start()
                        } else if (currentTranslation != 0f) {
                            restoreShiftedRoot()
                        }
                    }
                }
            }
        }

        fun attachInputEnhancements(editText: EditText) {
            if (editText.getTag(TAG_WATCHER_ATTACHED) == true) return
            editText.setTag(TAG_WATCHER_ATTACHED, true)

            val isMultiLine = (editText.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
            val currentAction = editText.imeOptions and EditorInfo.IME_MASK_ACTION
            if (!isMultiLine && (currentAction == EditorInfo.IME_ACTION_UNSPECIFIED || currentAction == EditorInfo.IME_ACTION_NONE)) {
                editText.imeOptions = (editText.imeOptions and EditorInfo.IME_MASK_ACTION.inv()) or EditorInfo.IME_ACTION_DONE
                editText.setOnEditorActionListener { v, actionId, _ ->
                    if (actionId == EditorInfo.IME_ACTION_DONE) {
                        hideKeyboard(activity, v)
                        true
                    } else {
                        false
                    }
                }
            }

            editText.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    if (editText.hasFocus() && currentImeBottom > 0) {
                        ensureEditTextVisible(editText, animateScroll = false)
                    }
                }
            })
        }

        // Listen for focus shifts to any EditText in this Activity
        contentRoot.viewTreeObserver.addOnGlobalFocusChangeListener { _, newFocus ->
            if (newFocus is EditText) {
                attachInputEnhancements(newFocus)
                if (currentImeBottom > 0) {
                    ensureEditTextVisible(newFocus, animateScroll = true)
                }
            }
        }

        // Listen for IME insets to show/position Done bar and prevent keyboard overlap
        ViewCompat.setOnApplyWindowInsetsListener(contentRoot) { _, windowInsets ->
            val imeInsets = windowInsets.getInsets(WindowInsetsCompat.Type.ime())
            val imeVisible = windowInsets.isVisible(WindowInsetsCompat.Type.ime()) && imeInsets.bottom > 0
            currentImeBottom = if (imeVisible) imeInsets.bottom else 0

            val lp = barContainer.layoutParams as FrameLayout.LayoutParams
            if (imeVisible) {
                lp.bottomMargin = imeInsets.bottom
                barContainer.layoutParams = lp
                barContainer.visibility = View.VISIBLE
                barContainer.bringToFront()

                val focused = activity.currentFocus
                if (focused is EditText) {
                    attachInputEnhancements(focused)
                    ensureEditTextVisible(focused, animateScroll = true)
                } else {
                    val primaryScroll = findFirstVerticalScrollView(contentRoot)
                    applyScrollPadding(primaryScroll, currentImeBottom)
                }
            } else {
                barContainer.visibility = View.GONE
                lp.bottomMargin = 0
                barContainer.layoutParams = lp
                applyScrollPadding(lastAdjustedScroll, 0)
                restoreShiftedRoot()
            }

            // Do not consume insets so child StatusBarUtils & bottomNav insets continue working 100%
            windowInsets
        }
        ViewCompat.requestApplyInsets(contentRoot)
    }

    fun hideKeyboard(activity: Activity, targetView: View? = null) {
        val view = targetView ?: activity.currentFocus ?: activity.window?.decorView
        if (view != null) {
            val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(view.windowToken, 0)
            view.clearFocus()
        }
    }

    private fun findEnclosingScrollView(view: View): View? {
        var parent = view.parent
        while (parent is View) {
            if (parent is NestedScrollView || parent is ScrollView) {
                return parent
            }
            parent = parent.parent
        }
        return null
    }

    private fun findFirstVerticalScrollView(root: View): View? {
        if (root is NestedScrollView || root is ScrollView) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val found = findFirstVerticalScrollView(root.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }
}
