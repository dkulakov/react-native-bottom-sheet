package com.swmansion.reactnativebottomsheet

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.swmansion.reactnativebottomsheet.host.WebPageScroll
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Asks real pages what scrolls at [TOUCH_X], [TOUCH_Y]. */
@RunWith(AndroidJUnit4::class)
class WebPageScrollInstrumentedTest {
  @Test
  fun reportsAnElementAtItsStart() {
    assertEquals(AT_START, scrollIn("<main>$ROWS</main>"))
  }

  @Test
  fun reportsAnElementAwayFromItsStart() {
    assertEquals(SCROLLED, scrollIn("<main>$ROWS</main>", "main.scrollTop = 300"))
  }

  @Test
  fun reportsNothingForContentThatFits() {
    assertEquals(NOTHING, scrollIn("<main>Short</main>"))
  }

  @Test
  fun reportsAnElementInAShadowRoot() {
    assertEquals(
      SCROLLED,
      scrollIn(
        "<x-panel>$ROWS</x-panel>",
        """
        var root = document.querySelector('x-panel').attachShadow({ mode: 'open' });
        root.innerHTML = '<div style="height: 400px; overflow-y: auto"><slot></slot></div>';
        root.firstChild.scrollTop = 300;
        """,
      ),
    )
  }

  @Test
  fun reportsASidewaysScroller() {
    assertEquals(
      SIDEWAYS,
      scrollIn(
        """<div style="overflow-x: auto"><div style="width: 3000px; height: 120px">Wide</div></div>""",
      ),
    )
  }

  @Test
  fun startsAReversedColumnAtItsTop() {
    val page = """<main style="display: flex; flex-direction: column-reverse">$ROWS</main>"""
    assertEquals(SCROLLED, scrollIn(page))
    assertEquals(AT_START, scrollIn(page, "main.scrollTop = -99999"))
  }

  @Test
  fun startsAnInvertedListAtItsVisualTop() {
    val page = """<main style="transform: scaleY(-1)">$ROWS</main>"""
    assertEquals(SCROLLED, scrollIn(page))
    assertEquals(AT_START, scrollIn(page, "main.scrollTop = 99999"))
  }

  @Test
  fun skipsAPanelThatDoesNotMoveTheTouchedBar() {
    for (position in listOf("fixed", "absolute")) {
      assertEquals(position, NOTHING, scrollIn(bar(position), "main.scrollTop = 300"))
    }
  }

  @Test
  fun reportsAPanelThatMovesTheTouchedBar() {
    val bars =
      mapOf(
        "sticky" to bar("sticky"),
        "fixed in a transformed panel" to bar("fixed; top: 300px", "transform: translateZ(0)"),
        "absolute in a positioned panel" to bar("absolute; top: 300px", "position: relative"),
      )
    for ((name, page) in bars) {
      assertEquals(name, SCROLLED, scrollIn(page, "main.scrollTop = 300"))
    }
  }

  @Test
  fun reportsAScrollerInsideAFixedOverlay() {
    val overlay = """<div style="position: fixed; inset: 0"><main id="inner">$ROWS</main></div>"""
    assertEquals(AT_START, scrollIn("<main>$overlay$ROWS</main>", "main.scrollTop = 300"))
  }

  private fun bar(position: String, panelStyle: String = "") =
    """
    <main style="$panelStyle">
      <nav style="top: 0; left: 0; width: 100%; height: 120px; position: $position">Bar</nav>
      $ROWS
    </main>
    """

  private fun scrollIn(body: String, script: String = ""): Scroll {
    val answered = CountDownLatch(1)
    val pageScroll = WebPageScroll()
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      scenario.onActivity { activity ->
        val webView = WebView(activity)
        webView.settings.javaScriptEnabled = true
        webView.webViewClient =
          object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
              val density = view.resources.displayMetrics.density
              pageScroll.ask(view, TOUCH_X * density, TOUCH_Y * density)
              // Answers come in order, so the page has answered by the time this runs.
              view.evaluateJavascript("0") { answered.countDown() }
            }
          }
        activity.setContentView(webView)
        val page = "$HEAD$body<script>var main = document.querySelector('main'); $script</script>"
        webView.loadDataWithBaseURL(null, page, "text/html", "utf-8", null)
      }
      assertTrue("the page did not answer", answered.await(10, TimeUnit.SECONDS))
    }
    return Scroll(
      vertically = pageScroll.scrollsVertically,
      fromStart = pageScroll.isScrolledFromStart,
      horizontally = pageScroll.scrollsHorizontally,
    )
  }

  private data class Scroll(
    val vertically: Boolean = false,
    val fromStart: Boolean = false,
    val horizontally: Boolean = false,
  )

  private companion object {
    // In CSS pixels.
    const val TOUCH_X = 100f
    const val TOUCH_Y = 60f

    val NOTHING = Scroll()
    val AT_START = Scroll(vertically = true)
    val SCROLLED = Scroll(vertically = true, fromStart = true)
    val SIDEWAYS = Scroll(horizontally = true)

    const val HEAD =
      """
      <!doctype html>
      <meta name="viewport" content="width=device-width, initial-scale=1">
      <style>body { margin: 0 } main { height: 400px; overflow-y: auto }</style>
      """
    val ROWS = """<div style="height: 48px; flex: none">Row</div>""".repeat(40)
  }
}
