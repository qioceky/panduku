// PanduKu — pembaca halaman Mode Web (ditulis dari nol untuk PanduKu).
// Hanya MEMBACA isi halaman: teks yang tampil, pilihan, dan label kolom isian.
// Tidak menekan, mengisi, atau mengubah apa pun di halaman.
(function () {
  function visible(el) {
    if (!el || !el.getBoundingClientRect) return false;
    var r = el.getBoundingClientRect();
    if (r.width === 0 && r.height === 0) return false;
    var s = window.getComputedStyle(el);
    return s.display !== 'none' && s.visibility !== 'hidden';
  }
  function clean(t) {
    return (t || '').replace(/\s+/g, ' ').trim();
  }
  var texts = [];
  var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null);
  var node;
  var seen = {};
  while ((node = walker.nextNode())) {
    var t = clean(node.nodeValue);
    if (t.length < 2) continue;
    var parent = node.parentElement;
    if (parent && !visible(parent)) continue;
    if (seen[t]) continue;
    seen[t] = true;
    texts.push(t);
    if (texts.join(' ').length > 7000) break;
  }
  var options = [];
  document.querySelectorAll('label, li, button, [role="option"], [role="radio"], [role="checkbox"]').forEach(function (el) {
    if (!visible(el)) return;
    var t = clean(el.innerText || el.textContent);
    if (t && t.length <= 300 && options.indexOf(t) === -1) options.push(t);
  });
  var inputs = [];
  document.querySelectorAll('input, textarea, select').forEach(function (el) {
    if (!visible(el)) return;
    var type = (el.getAttribute('type') || el.tagName).toLowerCase();
    if (type === 'hidden' || type === 'password') {
      inputs.push('[kolom ' + type + ' — tidak dibaca isinya]');
      return;
    }
    var label = '';
    if (el.id) {
      var lab = document.querySelector('label[for="' + el.id + '"]');
      if (lab) label = clean(lab.innerText);
    }
    if (!label) label = clean(el.getAttribute('placeholder') || el.getAttribute('aria-label') || el.name || '');
    inputs.push('[' + type + '] ' + (label || '(tanpa label)'));
  });
  return JSON.stringify({
    title: document.title || '',
    url: location.href,
    text: texts.join('\n').substring(0, 7000),
    options: options.slice(0, 60).join('\n'),
    inputs: inputs.slice(0, 40).join('\n')
  });
})()
