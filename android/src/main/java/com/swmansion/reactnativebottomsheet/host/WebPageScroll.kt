package com.swmansion.reactnativebottomsheet.host

import android.webkit.WebView

/**
 * What the page in a touched `WebView` scrolls under the touch.
 *
 * A `WebView` answers `canScrollVertically` for its document, or for an element Chromium has made
 * the page's main scroller because it fills the page. Any other element that scrolls inside the
 * page is known to the page alone, so the page is asked once per touch. The answer is asynchronous
 * and usually arrives before the finger passes the touch slop. A page that is busy, stopped or
 * crashed may never answer, so the wait is given up after [ANSWER_TIMEOUT_MS].
 *
 * The page can't see into an iframe, nor answer with JavaScript disabled; the touch is then treated
 * as landing on content that doesn't scroll.
 */
internal class WebPageScroll {
  private var asked = false
  private var answer = 0
  private var awaitingAnswer = false
  private var touchDownTime = 0L

  // Tells the answer being waited for from one that was superseded or given up on.
  private var question = 0

  val scrollsVertically: Boolean
    get() = answer and SCROLLS_VERTICALLY != 0

  /** Whether an element under the touch is scrolled away from its start. */
  val isScrolledFromStart: Boolean
    get() = answer and SCROLLED_FROM_START != 0

  val scrollsHorizontally: Boolean
    get() = answer and SCROLLS_HORIZONTALLY != 0

  fun beginTouch(eventTime: Long) {
    question++
    asked = false
    answer = 0
    awaitingAnswer = false
    touchDownTime = eventTime
  }

  /**
   * Whether the page has been asked about this touch and hasn't answered yet, as of an event at
   * [eventTime]. Past the timeout the touch counts as landing on content that doesn't scroll, and a
   * late answer is ignored, so that it can't change who owns the drag midway.
   */
  fun isAwaitingAnswer(eventTime: Long): Boolean {
    if (awaitingAnswer && eventTime - touchDownTime >= ANSWER_TIMEOUT_MS) {
      question++
      awaitingAnswer = false
    }
    return awaitingAnswer
  }

  /** Asks the page in [webView] about the point, in the view's pixels, unless already asked. */
  fun ask(webView: WebView, x: Float, y: Float) {
    if (asked || !webView.settings.javaScriptEnabled) return
    asked = true

    val askedQuestion = question
    awaitingAnswer = true
    webView.evaluateJavascript("$SCROLL_AT_POINT_JS($x, $y, ${webView.width})") { result ->
      if (question == askedQuestion) {
        answer = result?.toIntOrNull() ?: 0
        awaitingAnswer = false
      }
    }
  }

  private companion object {
    const val ANSWER_TIMEOUT_MS = 150L

    // Mirrored in the script below.
    const val SCROLLS_VERTICALLY = 1
    const val SCROLLED_FROM_START = 2
    const val SCROLLS_HORIZONTALLY = 4

    // Walks up from the touched element, through shadow roots and slots. The document's own
    // scroller is skipped, since the WebView reports it. A `column-reverse` scroller starts at its
    // bottom and scrolls into negative offsets, and React Native for Web inverts lists with a
    // negative vertical scale.
    //
    // Dragging a `fixed` or `absolute` element scrolls its containing block and what is around it,
    // not the ancestors in between, so those are skipped.
    const val SCROLL_AT_POINT_JS =
      """
      (function (x, y, width) {
        var viewport = window.visualViewport;
        var scale = viewport.width / width;
        x = viewport.offsetLeft + x * scale;
        y = viewport.offsetTop + y * scale;
        var node = document.elementFromPoint(x, y);
        while (node && node.shadowRoot) {
          var inner = node.shadowRoot.elementFromPoint(x, y);
          if (!inner || inner === node) break;
          node = inner;
        }
        function containsPositioned(style, position) {
          return (position === 'absolute' && style.position !== 'static') ||
            ['transform', 'translate', 'rotate', 'scale', 'perspective', 'filter', 'backdropFilter']
              .some(function (name) { return style[name] && style[name] !== 'none'; }) ||
            /transform|translate|rotate|scale|perspective|filter/.test(style.willChange) ||
            /paint|layout|content|strict/.test(style.contain);
        }
        var answer = 0;
        var position = null;
        for (; node; node = node.assignedSlot || node.parentNode || node.host) {
          if (node.nodeType !== 1 || node === document.scrollingElement) continue;
          var style = getComputedStyle(node);
          if (position && !containsPositioned(style, position)) continue;
          position = /fixed|absolute/.test(style.position) ? style.position : null;
          if (/auto|scroll/.test(style.overflowY) && node.scrollHeight > node.clientHeight) {
            answer |= 1;
            var range = node.scrollHeight - node.clientHeight;
            var fromStart = node.scrollTop;
            if (style.flexDirection === 'column-reverse') fromStart += range;
            if (new DOMMatrix(style.transform).d < 0) fromStart = range - fromStart;
            if (fromStart >= 1) answer |= 2;
          }
          if (/auto|scroll/.test(style.overflowX) && node.scrollWidth > node.clientWidth) {
            answer |= 4;
          }
        }
        return answer;
      })
      """
  }
}
