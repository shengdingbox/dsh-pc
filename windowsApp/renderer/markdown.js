(function (global) {
  'use strict';

  function escapeHtml(value) {
    return String(value ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function safeUrl(raw) {
    const url = String(raw ?? '').trim();
    if (/^https?:\/\//i.test(url) || /^mailto:/i.test(url)) return url;
    return null;
  }

  function renderInline(rawText) {
    let text = escapeHtml(rawText);
    const placeholders = [];
    const stash = (html) => {
      const index = placeholders.length;
      placeholders.push(html);
      return `\u0000P${index}\u0000`;
    };

    text = text.replace(/`([^`\n]+)`/g, (_match, code) => stash(`<code>${code}</code>`));

    text = text.replace(/\[([^\]\n]+)\]\(([^)\s]+)\)/g, (match, label, url) => {
      const decoded = url.replace(/&amp;/g, '&');
      const safe = safeUrl(decoded);
      if (!safe) return label;
      return stash(
        `<a href="${escapeHtml(safe)}" data-external-link="1" target="_blank" rel="noopener noreferrer">${label}</a>`
      );
    });

    text = text.replace(/(^|[\s(])(https?:\/\/[^\s<)\u0000]+)/g, (match, lead, url) => {
      const decoded = url.replace(/&amp;/g, '&');
      return `${lead}${stash(
        `<a href="${escapeHtml(decoded)}" data-external-link="1" target="_blank" rel="noopener noreferrer">${url}</a>`
      )}`;
    });

    text = text.replace(/\*\*([^*\n]+)\*\*/g, '<strong>$1</strong>');
    text = text.replace(/__([^_\n]+)__/g, '<strong>$1</strong>');
    text = text.replace(/~~([^~\n]+)~~/g, '<del>$1</del>');
    text = text.replace(/(^|[^*])\*([^*\n]+)\*(?!\*)/g, '$1<em>$2</em>');
    text = text.replace(/(^|[\s(])_([^_\n]+)_(?=[\s.,!?;:)]|$)/g, '$1<em>$2</em>');

    text = text.replace(/\u0000P(\d+)\u0000/g, (_match, index) => placeholders[Number(index)] ?? '');
    return text;
  }

  function parseTableRow(line) {
    let trimmed = line.trim();
    if (trimmed.startsWith('|')) trimmed = trimmed.slice(1);
    if (trimmed.endsWith('|')) trimmed = trimmed.slice(0, -1);
    const cells = [];
    let current = '';
    let escaped = false;
    for (const char of trimmed) {
      if (escaped) {
        if (char !== '|') current += '\\';
        current += char;
        escaped = false;
      } else if (char === '\\') {
        escaped = true;
      } else if (char === '|') {
        cells.push(current.trim());
        current = '';
      } else {
        current += char;
      }
    }
    if (escaped) current += '\\';
    cells.push(current.trim());
    return cells;
  }

  function isTableSeparator(line) {
    const trimmed = line.trim();
    if (!trimmed.includes('-') || !trimmed.includes('|')) return false;
    const cells = parseTableRow(trimmed);
    if (cells.length === 0) return false;
    return cells.every((cell) => /^:?-{2,}:?$/.test(cell.replace(/\s+/g, '')));
  }

  function alignClass(cell) {
    const value = cell.trim();
    if (value.startsWith(':') && value.endsWith(':')) return 'align-center';
    if (value.endsWith(':')) return 'align-right';
    return '';
  }

  function isBlockStart(line) {
    return (
      /^\s{0,3}(```+|~~~+)/.test(line) ||
      /^\s{0,3}#{1,6}(\s|$)/.test(line) ||
      /^\s{0,3}([-*_])(\s*\1){2,}\s*$/.test(line) ||
      /^\s{0,3}>\s?/.test(line) ||
      /^\s{0,3}([-*+]|\d+[.)])\s+/.test(line)
    );
  }

  function render(markdown, depth = 0) {
    const text = String(markdown ?? '').replace(/\r\n?/g, '\n');
    const lines = text.split('\n');
    const out = [];
    let index = 0;

    while (index < lines.length) {
      const line = lines[index];

      if (/^\s*$/.test(line)) {
        index += 1;
        continue;
      }

      const fence = /^\s{0,3}(`{3,}|~{3,})\s*([\w.+#-]*)\s*$/.exec(line);
      if (fence) {
        const marker = fence[1];
        const fenceChar = marker[0];
        const fenceLength = marker.length;
        const language = fence[2] || '';
        const codeLines = [];
        index += 1;
        while (index < lines.length) {
          const close = /^\s{0,3}(`{3,}|~{3,})\s*$/.exec(lines[index]);
          if (close && close[1][0] === fenceChar && close[1].length >= fenceLength) {
            index += 1;
            break;
          }
          codeLines.push(lines[index]);
          index += 1;
        }
        const code = codeLines.join('\n');
        out.push(
          `<div class="md-code" data-lang="${escapeHtml(language || 'text')}">` +
            `<div class="md-code-head"><span>${escapeHtml(language || 'text')}</span>` +
            `<button type="button" class="md-copy-btn" data-copy-code>复制</button></div>` +
            `<pre><code>${escapeHtml(code)}</code></pre></div>`
        );
        continue;
      }

      const heading = /^\s{0,3}(#{1,6})\s+(.*?)\s*#*\s*$/.exec(line);
      if (heading) {
        const level = heading[1].length;
        out.push(`<h${level} class="md-heading">${renderInline(heading[2])}</h${level}>`);
        index += 1;
        continue;
      }

      if (/^\s{0,3}([-*_])(\s*\1){2,}\s*$/.test(line)) {
        out.push('<hr class="md-hr">');
        index += 1;
        continue;
      }

      if (/^\s{0,3}>\s?/.test(line)) {
        const quoteLines = [];
        while (index < lines.length && /^\s{0,3}>\s?/.test(lines[index])) {
          quoteLines.push(lines[index].replace(/^\s{0,3}>\s?/, ''));
          index += 1;
        }
        const inner = depth < 3 ? render(quoteLines.join('\n'), depth + 1) : `<p>${renderInline(quoteLines.join('\n'))}</p>`;
        out.push(`<blockquote class="md-quote">${inner}</blockquote>`);
        continue;
      }

      if (line.includes('|') && index + 1 < lines.length && isTableSeparator(lines[index + 1])) {
        const headers = parseTableRow(line);
        const separators = parseTableRow(lines[index + 1]);
        if (headers.length > 0 && headers.length === separators.length) {
          const aligns = separators.map(alignClass);
          index += 2;
          const rows = [];
          while (index < lines.length && lines[index].trim() && lines[index].includes('|')) {
            const cells = parseTableRow(lines[index]);
            rows.push(cells);
            index += 1;
          }
          let html = '<div class="md-table-wrap"><table class="md-table"><thead><tr>';
          headers.forEach((cell, column) => {
            html += `<th class="${aligns[column] || ''}">${renderInline(cell)}</th>`;
          });
          html += '</tr></thead><tbody>';
          for (const row of rows) {
            html += '<tr>';
            for (let column = 0; column < headers.length; column += 1) {
              html += `<td class="${aligns[column] || ''}">${renderInline(row[column] ?? '')}</td>`;
            }
            html += '</tr>';
          }
          html += '</tbody></table></div>';
          out.push(html);
          continue;
        }
      }

      const listMatch = /^\s{0,3}([-*+]|\d+[.)])\s+/.exec(line);
      if (listMatch) {
        const ordered = /\d/.test(listMatch[1]);
        const items = [];
        while (index < lines.length) {
          const current = lines[index];
          const match = /^\s{0,3}([-*+]|\d+[.)])\s+(.*)$/.exec(current);
          if (match && /\d/.test(match[1]) === ordered) {
            let content = match[2];
            let taskPrefix = '';
            const task = /^\[([ xX])\]\s+(.*)$/.exec(content);
            if (task) {
              taskPrefix = `<span class="md-task ${task[1].toLowerCase() === 'x' ? 'checked' : ''}">${task[1].toLowerCase() === 'x' ? '✓' : '○'}</span>`;
              content = task[2];
            }
            // 续行（缩进非列表行）并入当前项。
            index += 1;
            while (
              index < lines.length &&
              lines[index].trim() &&
              /^\s{2,}\S/.test(lines[index]) &&
              !/^\s{0,3}([-*+]|\d+[.)])\s+/.test(lines[index].trim())
            ) {
              content += `\n${lines[index].trim()}`;
              index += 1;
            }
            items.push(`<li>${taskPrefix}${renderInline(content).replace(/\n/g, '<br>')}</li>`);
          } else {
            break;
          }
        }
        const tag = ordered ? 'ol' : 'ul';
        const startAttr = ordered && listMatch[1] !== '1.' ? ` start="${parseInt(listMatch[1], 10) || 1}"` : '';
        out.push(`<${tag} class="md-list"${startAttr}>${items.join('')}</${tag}>`);
        continue;
      }

      const paragraphLines = [line];
      index += 1;
      while (
        index < lines.length &&
        lines[index].trim() &&
        !isBlockStart(lines[index]) &&
        !(lines[index].includes('|') && index + 1 < lines.length && isTableSeparator(lines[index + 1]))
      ) {
        paragraphLines.push(lines[index]);
        index += 1;
      }
      out.push(`<p class="md-p">${renderInline(paragraphLines.join('\n')).replace(/\n/g, '<br>')}</p>`);
    }

    return out.join('');
  }

  global.DshMarkdown = { render, renderInline, escapeHtml };
})(typeof window !== 'undefined' ? window : globalThis);
