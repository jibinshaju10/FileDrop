package com.example.filedrop

/**
 * Builds the self-contained page served to whoever opens the phone's URL in a browser.
 * Everything — CSS, JS, even the "icons" (emoji) — is inlined into one HTML string so it
 * loads instantly with zero internet access and zero external requests.
 */
object WebUi {

    private fun escapeHtml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    fun buildIndexHtml(files: List<SharedFile>, deviceLabel: String): String {
        val safeDevice = escapeHtml(deviceLabel)
        val fileCount = files.size
        val subtitle = if (fileCount == 1) "1 file from $safeDevice" else "$fileCount files from $safeDevice"

        val cardsHtml = if (files.isEmpty()) {
            """<div class="empty">No files are being shared right now.</div>"""
        } else {
            files.mapIndexed { index, f ->
                val icon = Utils.fileIconFor(f.mimeType, f.name)
                val sizeLabel = Utils.formatFileSize(f.size)
                val safeName = escapeHtml(f.name)
                """
                <div class="card" style="animation-delay:${index * 80}ms" data-id="${f.id}" data-name="${safeName}" data-size="${f.size}">
                  <a class="card-link" href="files/${f.id}" download="${safeName}">
                    <div class="row">
                      <div class="icon">$icon</div>
                      <div class="meta">
                        <div class="name">$safeName</div>
                        <div class="size">$sizeLabel</div>
                      </div>
                      <div class="check">&#10003;</div>
                    </div>
                    <div class="progress"><div class="bar"></div></div>
                    <div class="status"></div>
                  </a>
                </div>
                """.trimIndent()
            }.joinToString("\n")
        }

        val zipButton = if (files.size > 1) {
            """<a class="zip-btn" href="download-all" download="FileDrop.zip">&#8681; Download all as .zip</a>"""
        } else ""

        return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1">
<title>FileDrop</title>
<style>
  :root {
    --bg: #F6F7F9;
    --surface: #FFFFFF;
    --primary: #3D6FFF;
    --text: #1A1A1A;
    --subtle: #6B7280;
    --success: #22C55E;
    --border: rgba(0,0,0,0.06);
  }
  @media (prefers-color-scheme: dark) {
    :root {
      --bg: #0F1117;
      --surface: #1C1F2A;
      --primary: #5B8AFF;
      --text: #F0F1F3;
      --subtle: #9CA3AF;
      --success: #4ADE80;
      --border: rgba(255,255,255,0.08);
    }
  }
  * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
  html, body {
    margin: 0; padding: 0;
    background: var(--bg);
    color: var(--text);
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
  }
  header {
    position: sticky; top: 0; z-index: 10;
    display: flex; align-items: center; gap: 10px;
    padding: 16px 20px;
    background: color-mix(in srgb, var(--bg) 75%, transparent);
    backdrop-filter: blur(12px);
    -webkit-backdrop-filter: blur(12px);
    border-bottom: 1px solid var(--border);
  }
  .dot {
    width: 10px; height: 10px; border-radius: 50%;
    background: var(--primary);
    animation: pulse 2s infinite;
    flex-shrink: 0;
  }
  @keyframes pulse {
    0%, 100% { opacity: 1; }
    50% { opacity: 0.35; }
  }
  .titles { display: flex; flex-direction: column; }
  .app-name { font-weight: 700; font-size: 17px; }
  .subtitle { font-size: 13px; color: var(--subtle); }
  main {
    padding: 16px; max-width: 560px; margin: 0 auto;
    padding-bottom: 60px;
  }
  .zip-btn {
    display: block; text-align: center;
    margin: 4px 0 16px 0; padding: 12px 16px;
    border-radius: 12px;
    background: var(--primary); color: #fff;
    text-decoration: none; font-weight: 600; font-size: 14px;
  }
  .card {
    background: var(--surface);
    border-radius: 16px;
    margin-bottom: 12px;
    box-shadow: 0 1px 2px rgba(0,0,0,0.04);
    opacity: 0;
    transform: translateY(12px);
    animation: enter 420ms ease forwards;
    overflow: hidden;
    transition: transform 180ms ease, box-shadow 180ms ease, background 300ms ease;
  }
  @keyframes enter {
    to { opacity: 1; transform: translateY(0); }
  }
  .card:hover { transform: translateY(-3px); box-shadow: 0 8px 20px rgba(0,0,0,0.10); }
  .card:active .row { transform: scale(0.97); }
  .card.done { background: color-mix(in srgb, var(--success) 14%, var(--surface)); }
  .card-link { display: block; text-decoration: none; color: inherit; padding: 14px 16px; }
  .row { display: flex; align-items: center; gap: 14px; transition: transform 120ms ease; }
  .icon { font-size: 28px; width: 36px; text-align: center; flex-shrink: 0; }
  .meta { flex: 1; min-width: 0; }
  .name { font-weight: 600; font-size: 15px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  .size { font-size: 13px; color: var(--subtle); margin-top: 2px; }
  .check {
    font-size: 18px; color: var(--success);
    opacity: 0; transform: scale(0.5);
    transition: opacity 200ms ease, transform 200ms ease;
  }
  .card.done .check { opacity: 1; transform: scale(1); }
  .progress {
    display: none;
    height: 4px; background: var(--border);
    border-radius: 2px; margin-top: 10px; overflow: hidden;
  }
  .progress .bar {
    height: 100%; width: 0%; background: var(--primary);
    transition: width 150ms ease;
  }
  .card.done .progress .bar { background: var(--success); }
  .status { font-size: 12px; color: var(--subtle); margin-top: 6px; min-height: 14px; }
  .empty { text-align: center; color: var(--subtle); padding: 60px 20px; font-size: 14px; }
  footer {
    text-align: center; font-size: 12px; color: var(--subtle);
    padding: 24px 0 8px 0;
  }
</style>
</head>
<body>
  <header>
    <div class="dot"></div>
    <div class="titles">
      <div class="app-name">FileDrop</div>
      <div class="subtitle">$subtitle</div>
    </div>
  </header>
  <main>
    $zipButton
    $cardsHtml
    <footer>&#9679; Served by FileDrop &mdash; no internet used</footer>
  </main>
<script>
(function () {
  function formatPct(received, total) {
    if (!total) return '';
    var pct = Math.min(100, Math.round((received / total) * 100));
    return pct + '%';
  }

  function wireCard(card) {
    var link = card.querySelector('.card-link');
    if (!link) return;
    var progress = card.querySelector('.progress');
    var bar = card.querySelector('.bar');
    var status = card.querySelector('.status');
    var url = link.getAttribute('href');
    var name = card.getAttribute('data-name');
    var totalSize = parseInt(card.getAttribute('data-size') || '0', 10);

    link.addEventListener('click', function (evt) {
      if (typeof fetch === 'undefined' || typeof ReadableStream === 'undefined') {
        return; // let the browser fall back to the plain download link
      }
      evt.preventDefault();
      if (card.classList.contains('downloading') || card.classList.contains('done')) return;
      card.classList.add('downloading');
      progress.style.display = 'block';
      status.textContent = 'Starting...';

      fetch(url).then(function (res) {
        if (!res.ok || !res.body) throw new Error('network');
        var total = totalSize || parseInt(res.headers.get('Content-Length') || '0', 10);
        var reader = res.body.getReader();
        var received = 0;
        var chunks = [];

        function pump() {
          return reader.read().then(function (result) {
            if (result.done) {
              var blob = new Blob(chunks);
              var blobUrl = URL.createObjectURL(blob);
              var a = document.createElement('a');
              a.href = blobUrl;
              a.download = name;
              document.body.appendChild(a);
              a.click();
              a.remove();
              setTimeout(function () { URL.revokeObjectURL(blobUrl); }, 4000);
              card.classList.remove('downloading');
              card.classList.add('done');
              bar.style.width = '100%';
              status.textContent = 'Done';
              return;
            }
            chunks.push(result.value);
            received += result.value.length;
            var pct = formatPct(received, total);
            if (pct) {
              bar.style.width = pct;
              status.textContent = 'Downloading... ' + pct;
            } else {
              status.textContent = 'Downloading...';
            }
            return pump();
          });
        }
        return pump();
      }).catch(function () {
        card.classList.remove('downloading');
        status.textContent = 'Failed - tap to retry';
      });
    });
  }

  document.querySelectorAll('.card').forEach(wireCard);

  var header = document.querySelector('header');
  window.addEventListener('scroll', function () {
    if (window.scrollY > 4) header.style.boxShadow = '0 1px 8px rgba(0,0,0,0.08)';
    else header.style.boxShadow = 'none';
  });
})();
</script>
</body>
</html>
""".trimIndent()
    }
}
