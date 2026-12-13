package com.swmansion.reactnativebottomsheet

import android.app.Activity
import android.content.Context
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.ScrollView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.facebook.react.internal.featureflags.ReactNativeFeatureFlagsForTests
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val WIDTH_PX = 1080
private const val HEIGHT_PX = 1920

private const val PREVIEW = 1
private const val LARGEST = 2

// What the page reports for the touched point; see `WebPageScroll`.
private const val NOTHING_SCROLLS = 0
private const val SCROLLS = 1
private const val SCROLLED = 1 or 2
private const val SCROLLS_SIDEWAYS = 1 or 4

// A WebView answers `canScrollVertically` for its document only, and never stops its parents from
// intercepting, so the sheet has to ask the page what scrolls under the touch and leave a drag the
// page took to it.
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], shadows = [TestArgumentsShadow::class])
class BottomSheetHostViewWebViewTest {
  @Before
  fun useLocalReactNativeFeatureFlags() {
    ReactNativeFeatureFlagsForTests.setUp()
  }

  @Test
  fun `an upward drag at the largest detent scrolls an element in the page`() {
    withWebView(LARGEST) { sheet, webView ->
      sheet.touchDown()
      webView.answer(SCROLLS)

      assertEquals(listOf(false, false), sheet.interceptsMoves(-60f, -120f))
    }
  }

  @Test
  fun `a downward drag at the largest detent scrolls a scrolled element in the page`() {
    withWebView(LARGEST) { sheet, webView ->
      sheet.touchDown()
      webView.answer(SCROLLED)

      assertEquals(listOf(false, false), sheet.interceptsMoves(60f, 120f))
    }
  }

  @Test
  fun `a downward drag at the largest detent moves the sheet when the element is at its start`() {
    withWebView(LARGEST) { sheet, webView ->
      sheet.touchDown()
      webView.answer(SCROLLS)

      assertEquals(listOf(true), sheet.interceptsMoves(60f))
    }
  }

  @Test
  fun `a page with nothing to scroll leaves both directions to the sheet`() {
    for (dy in listOf(-60f, 60f)) {
      withWebView(LARGEST) { sheet, webView ->
        sheet.touchDown()
        webView.answer(NOTHING_SCROLLS)

        assertEquals("dy=$dy", listOf(true), sheet.interceptsMoves(dy))
      }
    }
  }

  @Test
  fun `the sheet waits for the page at the largest detent`() {
    withWebView(LARGEST) { sheet, webView ->
      sheet.touchDown()
      assertEquals(listOf(false), sheet.interceptsMoves(60f))

      webView.answer(SCROLLS)
      assertEquals(listOf(true), sheet.interceptsMoves(80f))
    }
  }

  @Test
  fun `the sheet stops waiting for a page that does not answer`() {
    for (dy in listOf(-60f, 60f)) {
      withWebView(LARGEST) { sheet, _ ->
        sheet.touchDown()
        assertEquals("dy=$dy", listOf(false), sheet.interceptsMoves(dy, afterMs = 100))

        assertEquals("dy=$dy", listOf(true), sheet.interceptsMoves(dy, afterMs = 200))
      }
    }
  }

  @Test
  fun `an answer that comes after the sheet stopped waiting is ignored`() {
    withWebView(LARGEST) { sheet, webView ->
      sheet.touchDown()
      // A sideways move is left alone, but it ends the wait.
      assertEquals(listOf(false), sheet.interceptsMoves(60f, dx = 120f, afterMs = 200))

      webView.answer(SCROLLED)
      assertEquals(listOf(true), sheet.interceptsMoves(160f, dx = 120f, afterMs = 220))
    }
  }

  @Test
  fun `the sheet moves below the largest detent without waiting for the page`() {
    for (dy in listOf(-60f, 60f)) {
      withWebView(PREVIEW) { sheet, _ ->
        sheet.touchDown()

        assertEquals("dy=$dy", listOf(true), sheet.interceptsMoves(dy))
      }
    }
  }

  @Test
  fun `an element in the page keeps the drag in the none direction`() {
    withWebView(PREVIEW) { sheet, webView ->
      sheet.scrollExpandCoordination = 0
      sheet.touchDown()
      assertEquals(listOf(false), sheet.interceptsMoves(-60f))

      webView.answer(SCROLLS)
      assertEquals(listOf(false), sheet.interceptsMoves(-80f))
    }
  }

  @Test
  fun `a page without JavaScript is not asked`() {
    withWebView(LARGEST) { sheet, webView ->
      webView.settings.javaScriptEnabled = false
      sheet.touchDown()

      assertNull(shadowOf(webView).lastEvaluatedJavascript)
      assertEquals(listOf(true), sheet.interceptsMoves(60f))
    }
  }

  @Test
  fun `an answer for an earlier touch is ignored`() {
    withWebView(LARGEST) { sheet, webView ->
      sheet.touchDown()
      val lateAnswer = shadowOf(webView).lastEvaluatedJavascriptCallback
      sheet.touchDown()
      lateAnswer.onReceiveValue("$NOTHING_SCROLLS")

      assertEquals(listOf(false), sheet.interceptsMoves(60f))
    }
  }

  @Test
  fun `a shallow diagonal drag over a sideways scrolling element is left to it`() {
    withWebView(LARGEST) { sheet, webView ->
      sheet.touchDown()
      webView.answer(SCROLLS_SIDEWAYS)

      assertEquals(listOf(false), sheet.interceptsMoves(60f, dx = 120f))
    }
  }

  @Test
  fun `a shallow diagonal drag waits for the page to report a sideways scrolling element`() {
    withWebView(PREVIEW) { sheet, webView ->
      webView.documentScrollRange = 1000
      sheet.touchDown()
      assertEquals(listOf(false), sheet.interceptsMoves(-60f, dx = 120f))

      webView.answer(NOTHING_SCROLLS)
      assertEquals(listOf(true), sheet.interceptsMoves(-80f, dx = 160f))
    }
  }

  @Test
  fun `a scrolled parent of the web view keeps a downward drag from an element at its start`() {
    withWebView(LARGEST) { sheet, webView ->
      webView.list.scrollOffset = 40
      sheet.touchDown()
      webView.answer(SCROLLS)

      assertEquals(listOf(false), sheet.interceptsMoves(60f))
    }
  }

  @Test
  fun `a downward drag stays with the page after the page reaches its start`() {
    withWebView(LARGEST) { sheet, webView ->
      webView.documentScrollRange = 1000
      webView.documentScrollOffset = 40
      sheet.touchDown()
      webView.answer(NOTHING_SCROLLS)
      assertEquals(listOf(false), sheet.interceptsMoves(40f))

      webView.documentScrollOffset = 0
      assertEquals(listOf(false, false), sheet.interceptsMoves(80f, 160f))
    }
  }

  @Test
  fun `a scrolled page keeps a downward drag it took before answering`() {
    withWebView(LARGEST) { sheet, webView ->
      webView.documentScrollRange = 1000
      webView.documentScrollOffset = 40
      sheet.touchDown()
      assertEquals(listOf(false), sheet.interceptsMoves(40f))

      webView.documentScrollOffset = 0
      webView.answer(NOTHING_SCROLLS)
      assertEquals(listOf(false), sheet.interceptsMoves(80f))
    }
  }

  @Test
  fun `a drag that scrolled the page up stays with the page when it turns back`() {
    withWebView(LARGEST) { sheet, webView ->
      webView.documentScrollRange = 1000
      sheet.touchDown()
      webView.answer(NOTHING_SCROLLS)

      assertEquals(listOf(false, false), sheet.interceptsMoves(-60f, 60f))
    }
  }

  @Test
  fun `a drag from the start of the page moves the sheet on the next touch`() {
    withWebView(LARGEST) { sheet, webView ->
      webView.documentScrollRange = 1000
      sheet.touchDown()
      webView.answer(NOTHING_SCROLLS)
      sheet.interceptsMoves(-60f)

      sheet.touchDown()
      webView.answer(NOTHING_SCROLLS)
      assertEquals(listOf(true), sheet.interceptsMoves(60f))
    }
  }

  @Test
  fun `a drag the page kept and the system cancelled leaves the next touch to the sheet`() {
    withWebView(LARGEST) { sheet, webView ->
      webView.documentScrollRange = 1000
      webView.documentScrollOffset = 40
      sheet.touchDown()
      webView.answer(NOTHING_SCROLLS)
      assertEquals(listOf(false), sheet.interceptsMoves(60f))
      sheet.intercepts(MotionEvent.ACTION_CANCEL, dx = 0f, dy = 60f)

      webView.documentScrollOffset = 0
      sheet.touchDown()
      webView.answer(NOTHING_SCROLLS)
      assertEquals(listOf(true), sheet.interceptsMoves(60f))
    }
  }

  @Test
  fun `a scrolled list keeps a downward drag from a web view in it`() {
    withWebViewInList(LARGEST) { sheet, webView ->
      webView.list.scrollOffset = 40
      sheet.touchDown()
      webView.answer(NOTHING_SCROLLS)

      assertEquals(listOf(false), sheet.interceptsMoves(60f))
    }
  }

  @Test
  fun `a list at its start leaves a downward drag from a web view in it to the sheet`() {
    withWebViewInList(LARGEST) { sheet, webView ->
      sheet.touchDown()
      webView.answer(NOTHING_SCROLLS)

      assertEquals(listOf(true), sheet.interceptsMoves(60f))
    }
  }

  @Test
  fun `the scroll offset of a web view in a list does not matter`() {
    withWebViewInList(LARGEST) { sheet, webView ->
      webView.documentScrollOffset = 40
      sheet.touchDown()
      webView.answer(SCROLLED)

      assertEquals(listOf(true), sheet.interceptsMoves(60f))
    }
  }

  @Test
  fun `the sheet does not wait for a web view in a list`() {
    withWebViewInList(LARGEST) { sheet, _ ->
      sheet.touchDown()

      assertEquals(listOf(true), sheet.interceptsMoves(60f))
    }
  }

  @Test
  fun `a web view in a list leaves a handoff drag to the list`() {
    withWebViewInList(PREVIEW) { sheet, webView ->
      sheet.scrollExpandCoordination = 2
      sheet.touchDown()
      webView.answer(NOTHING_SCROLLS)

      assertEquals(listOf(false), sheet.interceptsMoves(-60f))
    }
  }

  private fun BottomSheetHostView.touchDown() {
    intercepts(MotionEvent.ACTION_DOWN, dx = 0f, dy = 0f)
  }

  /** Whether the sheet intercepts each move; offsets are in px, and time in ms, from touch-down. */
  private fun BottomSheetHostView.interceptsMoves(
    vararg dys: Float,
    dx: Float = 0f,
    afterMs: Long = 0,
  ) = dys.map { intercepts(MotionEvent.ACTION_MOVE, dx, it, afterMs) }

  // The touch lands 100dp above the bottom edge, inside the page at every open detent.
  private fun BottomSheetHostView.intercepts(
    action: Int,
    dx: Float,
    dy: Float,
    afterMs: Long = 0,
  ): Boolean {
    val x = WIDTH_PX / 2f + dx
    val y = HEIGHT_PX - 100f * resources.displayMetrics.density + dy
    val event = MotionEvent.obtain(1_000L, 1_000L + afterMs, action, x, y, 0)
    return try {
      onInterceptTouchEvent(event)
    } finally {
      event.recycle()
    }
  }

  private fun WebView.answer(scroll: Int) {
    shadowOf(this).lastEvaluatedJavascriptCallback.onReceiveValue("$scroll")
  }

  /** Robolectric's WebView has no page, so the document's scrolling is set by hand. */
  private class TestWebView(context: Context) : WebView(context) {
    var documentScrollRange = 0
    var documentScrollOffset = 0

    override fun canScrollVertically(direction: Int): Boolean =
      if (direction < 0) documentScrollOffset > 0 else documentScrollOffset < documentScrollRange
  }

  /** Stands in for the content around the web view; a plain container until it has a range. */
  private class TestList(context: Context) : ScrollView(context) {
    var scrollRange = 0
    var scrollOffset = 0

    override fun canScrollVertically(direction: Int): Boolean =
      if (direction < 0) scrollOffset > 0 else scrollOffset < scrollRange
  }

  private val WebView.list
    get() = parent as TestList

  /** Both can scroll, but Android gives vertical drags to the list, as with an ad banner in it. */
  private fun withWebViewInList(index: Int, block: (BottomSheetHostView, TestWebView) -> Unit) =
    withWebView(index) { sheet, webView ->
      webView.documentScrollRange = 1000
      webView.list.scrollRange = 1000
      block(sheet, webView)
    }

  private fun withWebView(index: Int, block: (BottomSheetHostView, TestWebView) -> Unit) {
    val controller = Robolectric.buildActivity(Activity::class.java).setup()
    val activity = controller.get()
    val sheet = BottomSheetHostView(activity)
    try {
      sheet.animateIn = false
      sheet.setDetents(listOf(points(0.0), points(300.0), points(600.0)))
      sheet.setIndex(index)
      // Stands in for the Fabric-measured content wrapper; the host places it.
      val content = TestList(activity)
      val webView = TestWebView(activity)
      webView.settings.javaScriptEnabled = true
      content.addView(webView)
      sheet.addSheetChild(content, 0)
      activity.setContentView(sheet, ViewGroup.LayoutParams(WIDTH_PX, HEIGHT_PX))
      layout(sheet, content)
      // Robolectric's WebView ignores the frame its parent's layout assigns.
      webView.right = content.width
      webView.bottom = content.height
      block(sheet, webView)
    } finally {
      sheet.destroy()
      shadowOf(Looper.getMainLooper()).idle()
      controller.close()
    }
  }

  private fun layout(sheet: BottomSheetHostView, content: View) {
    val density = sheet.resources.displayMetrics.density
    content.measure(
      View.MeasureSpec.makeMeasureSpec(WIDTH_PX, View.MeasureSpec.EXACTLY),
      View.MeasureSpec.makeMeasureSpec((600 * density).toInt(), View.MeasureSpec.EXACTLY),
    )
    sheet.measure(
      View.MeasureSpec.makeMeasureSpec(WIDTH_PX, View.MeasureSpec.EXACTLY),
      View.MeasureSpec.makeMeasureSpec(HEIGHT_PX, View.MeasureSpec.EXACTLY),
    )
    sheet.layout(0, 0, WIDTH_PX, HEIGHT_PX)
    shadowOf(Looper.getMainLooper()).idle()
  }

  private fun points(value: Double): Map<String, Any> = mapOf("value" to value, "kind" to "points")
}
