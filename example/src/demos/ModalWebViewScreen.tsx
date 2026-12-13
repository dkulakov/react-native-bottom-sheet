import { useState } from 'react';
import { Button, Linking, StyleSheet } from 'react-native';
import { WebView, type WebViewProps } from 'react-native-webview';
import {
  ModalBottomSheet,
  type Detent,
} from '@swmansion/react-native-bottom-sheet';

import {
  DemoScreen,
  MODAL_SCRIM_COLOR,
  SheetBackground,
  SheetHeader,
} from '../demoShared';

const DETENTS: Detent[] = [0, 400, 'content'];

const ROWS = Array.from(
  { length: 48 },
  (_, i) => `<div class="row">Web item ${i + 1}</div>`
).join('');

const HEAD = `<!doctype html>
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <style>
    * { box-sizing: border-box; }
    body { margin: 0; font: 16px sans-serif; }
    .row { height: 48px; padding: 14px 16px; border-bottom: 1px solid #eee; }
  </style>
`;

const WEBSITE_URL = 'https://docs.swmansion.com/react-native-bottom-sheet/';

type Page = { title: string; source: WebViewProps['source'] };

const DOCUMENT_PAGE: Page = {
  title: 'Document scrolls',
  source: { html: `${HEAD}${ROWS}` },
};

// The document is as tall as the web view and an element inside it scrolls, as
// in most web apps.
const ELEMENT_PAGE: Page = {
  title: 'Element scrolls',
  source: {
    html: `${HEAD}
      <style>
        html, body { height: 100%; overflow: hidden; }
        main { height: 100%; overflow-y: auto; }
      </style>
      <main>${ROWS}</main>`,
  },
};

const WEBSITE: Page = {
  title: 'Website with links',
  source: { uri: WEBSITE_URL },
};

const PAGES = [DOCUMENT_PAGE, ELEMENT_PAGE, WEBSITE];

// Links within the website load in the web view; the rest open in the browser.
const shouldLoadInWebView: WebViewProps['onShouldStartLoadWithRequest'] = ({
  url,
  isTopFrame = true,
}) => {
  if (!isTopFrame || !url.startsWith('http') || url.startsWith(WEBSITE_URL)) {
    return true;
  }
  Linking.openURL(url);
  return false;
};

export const ModalWebViewScreen = () => {
  const [index, setIndex] = useState(0);
  const [page, setPage] = useState(DOCUMENT_PAGE);

  return (
    <DemoScreen
      title="Modal with WebView"
      sheet={
        <ModalBottomSheet
          index={index}
          detents={DETENTS}
          onIndexChange={setIndex}
          scrimColor={MODAL_SCRIM_COLOR}
          surface={<SheetBackground style={StyleSheet.absoluteFill} />}
        >
          <SheetHeader title={page.title} onClose={() => setIndex(0)} />
          <WebView
            source={page.source}
            style={styles.webView}
            onShouldStartLoadWithRequest={shouldLoadInWebView}
            // Links that ask for a new window.
            onOpenWindow={({ nativeEvent }) =>
              Linking.openURL(nativeEvent.targetUrl)
            }
          />
        </ModalBottomSheet>
      }
    >
      <Button title="Open sheet" onPress={() => setIndex(1)} />
      <Button title="Open fully" onPress={() => setIndex(2)} />
      {PAGES.map((item) => (
        <Button
          key={item.title}
          title={item.title}
          disabled={item === page}
          onPress={() => setPage(item)}
        />
      ))}
    </DemoScreen>
  );
};

const styles = StyleSheet.create({
  webView: {
    backgroundColor: 'transparent',
  },
});
