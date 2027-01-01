package com.filedrop

/**
 * Builds the self-contained page served to whoever opens the phone's URL in a browser.
 * Everything — CSS, JS, even the SVG icons — is inlined into one HTML string so it
 * loads instantly with zero internet access and zero external requests.
 */
object WebUi {

    private fun escapeHtml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun svg(body: String): String =
        """<svg viewBox="0 0 24 24" aria-hidden="true" focusable="false">$body</svg>"""

    private fun iconFor(kind: FileKind): String = svg(
        when (kind) {
            FileKind.IMAGE -> """<rect x="3" y="4" width="18" height="16" rx="2"/><circle cx="8.5" cy="9" r="1.5"/><path d="M4 18l5-5 3 3 4-4 5 5"/>"""
            FileKind.AUDIO -> """<path d="M9 17V6l10-2v11"/><circle cx="6.5" cy="17" r="2.5"/><circle cx="16.5" cy="15" r="2.5"/>"""
            FileKind.VIDEO -> """<rect x="3" y="5" width="18" height="14" rx="2"/><path d="M10 9l5 3-5 3z"/>"""
            FileKind.DOCUMENT -> """<path d="M6 3h8l4 4v14H6z"/><path d="M14 3v4h4M9 12h6M9 16h6"/>"""
            FileKind.ARCHIVE -> """<path d="M4 9v11h16V9"/><path d="M3 4h18v5H3zM10 13h4"/>"""
            FileKind.OTHER -> """<path d="M6 3h8l4 4v14H6z"/><path d="M14 3v4h4"/>"""
        }
    )

    private val downloadIcon = svg("""<path d="M12 4v11M7 11l5 5 5-5M5 20h14"/>""")
    private val doneIcon = svg("""<path d="M5 13l4 4L19 7"/>""")

    fun buildIndexHtml(files: List<SharedFile>, deviceLabel: String): String {
        val safeDevice = escapeHtml(deviceLabel)
        val fileCount = files.size
        val subtitle = if (fileCount == 1) "1 file from $safeDevice" else "$fileCount files from $safeDevice"

        val listHtml = if (files.isEmpty()) {
            """<p class="empty">No files are being shared right now.</p>"""
        } else {
            files.joinToString("\n", prefix = "<ul class=\"files\">\n", postfix = "\n</ul>") { f ->
                val icon = iconFor(Utils.fileKindFor(f.mimeType, f.name))
                val sizeLabel = Utils.formatFileSize(f.size)
                val safeName = escapeHtml(f.name)
                """
                <li class="card" data-name="$safeName" data-size="${f.size}">
                  <a class="card-link" href="files/${f.id}" download="$safeName">
                    <span class="icon">$icon</span>
                    <span class="meta">
                      <span class="name">$safeName</span>
                      <span class="size">$sizeLabel</span>
                    </span>
                    <span class="action">
                      <span class="get">$downloadIcon</span>
                      <span class="check">$doneIcon</span>
                    </span>
                  </a>
                  <div class="progress" role="progressbar" aria-label="Downloading $safeName" aria-valuemin="0" aria-valuemax="100" hidden><div class="bar"></div></div>
                  <p class="status" role="status"></p>
                </li>
                """.trimIndent()
            }
        }

        val zipButton = if (files.size > 1) {
            """<a class="zip-btn" href="download-all" download="FileDrop.zip">$downloadIcon Download all as .zip</a>"""
        } else ""

        return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="color-scheme" content="light dark">
<title>FileDrop</title>
<style>
  /* Mirrors ui/theme/Color.kt */
  :root {
    color-scheme: light dark;
    --bg: #F6F7F9;
    --surface: #FFFFFF;
    --primary: #2F5BE8;
    --on-primary: #FFFFFF;
    --primary-container: #DDE5FF;
    --on-primary-container: #0A2472;
    --text: #1A1A1A;
    --subtle: #565D6B;
    --success: #15803D;
    --error: #B3261E;
    --track: #E0E3EB;
    --border: #D5D9E2;
  }
  @media (prefers-color-scheme: dark) {
    :root {
      --bg: #0F1117;
      --surface: #1C1F2A;
      --primary: #8FAEFF;
      --on-primary: #0A2472;
      --primary-container: #2A448F;
      --on-primary-container: #DDE5FF;
      --text: #F0F1F3;
      --subtle: #A9B0BE;
      --success: #4ADE80;
      --error: #F2B8B5;
      --track: #343948;
      --border: #343948;
    }
  }
  * { box-sizing: border-box; }
  body {
    margin: 0;
    background: var(--bg);
    color: var(--text);
    font: 1rem/1.5 system-ui, -apple-system, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
  }
  svg {
    width: 24px; height: 24px; display: block; flex-shrink: 0;
    fill: none; stroke: currentColor; stroke-width: 2;
    stroke-linecap: round; stroke-linejoin: round;
  }
  header { border-bottom: 1px solid var(--border); }
  .wrap { max-width: 600px; margin: 0 auto; padding: 16px; }
  h1 { margin: 0; font-size: 1.375rem; line-height: 1.3; font-weight: 600; }
  .subtitle { margin: 0; font-size: .875rem; color: var(--subtle); overflow-wrap: anywhere; }
  a:focus-visible { outline: 3px solid var(--primary); outline-offset: 2px; }
  .zip-btn {
    display: flex; align-items: center; justify-content: center; gap: 8px;
    min-height: 48px; margin-bottom: 16px; padding: 10px 24px;
    border-radius: 24px;
    background: var(--primary); color: var(--on-primary);
    text-decoration: none; font-weight: 600;
  }
  .files { list-style: none; margin: 0; padding: 0; display: grid; gap: 8px; }
  .card {
    min-width: 0;
    background: var(--surface);
    border: 1px solid var(--border);
    border-radius: 12px;
  }
  .card-link {
    display: flex; align-items: center; gap: 16px;
    min-height: 72px; padding: 12px 16px;
    border-radius: 12px;
    color: inherit; text-decoration: none;
  }
  @media (hover: hover) {
    .card-link:hover { background: color-mix(in srgb, var(--primary) 8%, transparent); }
    .zip-btn:hover { box-shadow: 0 1px 4px rgba(0,0,0,.3); }
  }
  .icon {
    display: grid; place-items: center; flex-shrink: 0;
    width: 48px; height: 48px; border-radius: 8px;
    background: var(--primary-container); color: var(--on-primary-container);
  }
  .meta { flex: 1; min-width: 0; }
  .name, .size { display: block; }
  .name { font-weight: 500; overflow-wrap: anywhere; }
  .size { font-size: .875rem; color: var(--subtle); }
  .get { color: var(--primary); }
  .check { display: none; color: var(--success); }
  .card.done .get { display: none; }
  .card.done .check { display: block; }
  .progress {
    height: 4px; margin: 0 16px;
    background: var(--track); border-radius: 2px; overflow: hidden;
  }
  .bar { height: 100%; width: 0; background: var(--primary); transition: width 150ms ease; }
  .card.done .bar { background: var(--success); }
  .status { margin: 0; padding: 6px 16px 12px; font-size: .875rem; color: var(--subtle); }
  .status:empty { padding: 0; }
  .card.failed .status { color: var(--error); }
  .empty { text-align: center; color: var(--subtle); padding: 48px 16px; }
  footer { text-align: center; font-size: .875rem; color: var(--subtle); padding: 24px 0 8px; }
  @media (prefers-reduced-motion: reduce) { .bar { transition: none; } }
</style>
</head>
<body>
  <header>
    <div class="wrap">
      <h1>FileDrop</h1>
      <p class="subtitle">$subtitle</p>
    </div>
  </header>
  <main class="wrap">
    $zipButton
    $listHtml
    <footer>Sent directly from the phone. No internet used.</footer>
  </main>
<script>
(function () {
  function wireCard(card) {
    var link = card.querySelector('.card-link');
    var progress = card.querySelector('.progress');
    var bar = card.querySelector('.bar');
    var status = card.querySelector('.status');
    var url = link.getAttribute('href');
    var name = card.getAttribute('data-name');
    var totalSize = parseInt(card.getAttribute('data-size') || '0', 10);

    function setProgress(pct) {
      bar.style.width = pct + '%';
      progress.setAttribute('aria-valuenow', pct);
    }

    link.addEventListener('click', function (evt) {
      if (typeof fetch === 'undefined' || typeof ReadableStream === 'undefined') {
        return; // let the browser fall back to the plain download link
      }
      evt.preventDefault();
      if (card.classList.contains('downloading')) return;
      card.classList.remove('done', 'failed');
      card.classList.add('downloading');
      setProgress(0);
      progress.hidden = false;
      // The running percentage is hidden from screen readers so the live region doesn't
      // announce every change; the progress bar exposes it instead.
      status.textContent = 'Downloading… ';
      var percent = document.createElement('span');
      percent.setAttribute('aria-hidden', 'true');
      status.appendChild(percent);

      fetch(url).then(function (res) {
        if (!res.ok || !res.body) throw new Error('network');
        var total = totalSize || parseInt(res.headers.get('Content-Length') || '0', 10);
        var reader = res.body.getReader();
        var received = 0;
        var chunks = [];

        function pump() {
          return reader.read().then(function (result) {
            if (result.done) {
              var blobUrl = URL.createObjectURL(new Blob(chunks));
              var a = document.createElement('a');
              a.href = blobUrl;
              a.download = name;
              document.body.appendChild(a);
              a.click();
              a.remove();
              setTimeout(function () { URL.revokeObjectURL(blobUrl); }, 4000);
              card.classList.remove('downloading');
              card.classList.add('done');
              setProgress(100);
              status.textContent = 'Downloaded';
              return;
            }
            chunks.push(result.value);
            received += result.value.length;
            if (total) {
              var pct = Math.min(100, Math.round((received / total) * 100));
              setProgress(pct);
              percent.textContent = pct + '%';
            }
            return pump();
          });
        }
        return pump();
      }).catch(function () {
        card.classList.remove('downloading');
        card.classList.add('failed');
        progress.hidden = true;
        status.textContent = 'Download failed. Select the file to try again.';
      });
    });
  }

  document.querySelectorAll('.card').forEach(wireCard);
})();
</script>
</body>
</html>
""".trimIndent()
    }
}
