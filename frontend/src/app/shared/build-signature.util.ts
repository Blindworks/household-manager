/** The hashed entry files of a production build; ng serve has no hashes and yields none. */
const ENTRY_FILES = /\b(?:main|polyfills|styles)-[A-Z0-9]{8,}\.(?:js|css)\b/g;

/**
 * Identifies a frontend build by the hashed entry files its index.html names.
 * Every code or style change renames at least one of them. Null when the text
 * is no index.html of a production build (dev server, sign-in or error page).
 */
export function buildSignature(html: string): string | null {
  const files = [...new Set(html.match(ENTRY_FILES) ?? [])].sort();
  return files.some(file => file.startsWith('main-')) ? files.join(' ') : null;
}

/** Signature of the build that is running in this document. */
export function runningBuildSignature(doc: Document): string | null {
  const urls = Array.from(doc.querySelectorAll('script[src], link[href]'))
    .map(element => element.getAttribute('src') ?? element.getAttribute('href') ?? '');
  return buildSignature(urls.join('\n'));
}
