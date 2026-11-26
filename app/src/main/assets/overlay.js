// overlay.js (ฉบับ Google TV) — ดัดแปลงจาก py-kiosk-windows/overlay.js
// - เปิดเมนูจากรีโมท: MainActivity เรียก window.__kioskOpenMenu() (OK ค้าง 3 วิ / ย้อนกลับ 5 ครั้ง / ปุ่ม Menu)
// - ปุ่มใหญ่ อ่านง่ายจากระยะไกล มีกรอบสีบอกปุ่มที่เลือก เลื่อนด้วยปุ่มลูกศร
// - แจ้งฝั่ง Java ว่าเมนูเปิด/ปิด (menu_state) เพื่อพักโหมดเคอร์เซอร์ระหว่างเปิดเมนู
// - แตะด้านบนกลางจอ (ด้วยเคอร์เซอร์) / Ctrl+Shift+Q ก็เปิดเมนูได้
// - กันซูม (ถ้าเปิด zoom_disabled)
// ใช้ Shadow DOM + constructable stylesheet: CSS ของหน้าเว็บไม่ตีกับเมนู และไม่โดน CSP ของหน้าเว็บบล็อก
(function kioskOverlay() {
  'use strict';
  var OPTS = __KIOSK_OPTS__;
  if (document.getElementById('__kiosk_host')) return;
  if (!document.body) { document.addEventListener('DOMContentLoaded', kioskOverlay); return; }

  function api() { return (window.pywebview && window.pywebview.api) || null; }
  function goHome() {
    var a = api(); if (!a) return;
    a.get_home_url().then(function (u) { if (u) window.location.href = u; });
  }

  // ---------------------------------------------------------------- กันซูม
  if (OPTS.zoom_disabled && !window.__kioskZoomGuard) {
    window.__kioskZoomGuard = true;
    window.addEventListener('wheel', function (e) { if (e.ctrlKey) e.preventDefault(); }, { passive: false });
    window.addEventListener('keydown', function (e) {
      if (e.ctrlKey && ['+', '-', '=', '0'].indexOf(e.key) >= 0) e.preventDefault();
    }, true);
    document.addEventListener('gesturestart', function (e) { e.preventDefault(); });
  }

  // ---------------------------------------------------------------- DOM
  var host = document.createElement('div');
  host.id = '__kiosk_host';
  host.style.cssText = 'position:fixed;inset:0;pointer-events:none;z-index:2147483647;';
  document.documentElement.appendChild(host);
  var root = host.attachShadow({ mode: 'closed' });

  var css = new CSSStyleSheet();
  css.replaceSync([
    ':host{all:initial}',
    '*{box-sizing:border-box;font-family:"Segoe UI","Leelawadee UI",Tahoma,sans-serif}',
    '.hot{position:fixed;top:0;left:50%;transform:translateX(-50%);width:120px;height:48px;pointer-events:auto;cursor:default;',
    '  background:transparent;-webkit-tap-highlight-color:transparent}',
    '.backdrop{position:fixed;inset:0;background:rgba(15,23,42,.45);pointer-events:auto;display:none}',
    '.backdrop.show{display:block}',
    '.panel{position:fixed;top:50%;left:50%;transform:translate(-50%,-50%);width:min(560px,calc(100vw - 64px));max-height:calc(100vh - 48px);overflow:auto;background:#fff;color:#0f172a;',
    '  border-radius:18px;box-shadow:0 20px 50px rgba(0,0,0,.35);padding:24px 28px;pointer-events:auto;display:none}',
    '.panel.show{display:block}',
    '.panel.center{top:50%;left:50%;right:auto;transform:translate(-50%,-50%);width:min(760px,calc(100vw - 64px))}',
    'h2{margin:0 0 14px;font-size:26px;font-weight:600}',
    '.btn{display:flex;align-items:center;gap:10px;width:100%;min-height:60px;margin:8px 0;padding:0 20px;',
    '  border:1px solid #e2e8f0;border-radius:10px;background:#f8fafc;color:#0f172a;font-size:22px;cursor:pointer;text-align:left;outline:none}',
    '.btn:active{background:#e2e8f0}',
    '.btn:focus,.btn:focus-visible{box-shadow:0 0 0 4px #f59e0b;border-color:#f59e0b;transform:scale(1.02)}',
    'input:focus,input:focus-visible{outline:none;box-shadow:0 0 0 4px #f59e0b;border-color:#f59e0b}',
    '.check:focus-within{color:#b45309;font-weight:600}',
    '.hint{font-size:15px;color:#64748b;margin:10px 0 0;text-align:center}',
    '.btn.update{background:#ecfdf5;border-color:#6ee7b7;color:#047857;font-weight:600}',
    '.info{font-size:19px;color:#334155;line-height:1.5;margin:4px 0 8px}',
    '.btn.danger{background:#fef2f2;border-color:#fecaca;color:#b91c1c}',
    '.btn.primary{background:#0f766e;border-color:#0f766e;color:#fff;justify-content:center}',
    '.btn.ghost{background:#fff;justify-content:center}',
    '.row{display:flex;gap:8px}.row .btn{flex:1}',
    'label{display:block;font-size:18px;color:#475569;margin:12px 0 4px}',
    'input[type=text],input[type=password]{width:100%;height:56px;padding:0 14px;border:1px solid #cbd5e1;',
    '  border-radius:10px;font-size:21px;color:#0f172a;background:#fff}',
    '.check{display:flex;align-items:center;gap:12px;margin:14px 0 0;font-size:20px;color:#0f172a}',
    '.check input{width:28px;height:28px}',
    '.msg{min-height:24px;margin-top:8px;font-size:18px;color:#b91c1c}',
    '.ver{margin-top:10px;font-size:15px;color:#94a3b8;text-align:right}'
  ].join('\n'));
  root.adoptedStyleSheets = [css];

  function el(tag, attrs, children) {
    var e = document.createElement(tag);
    Object.keys(attrs || {}).forEach(function (k) {
      if (k === 'text') e.textContent = attrs[k];
      else if (k === 'onclick') e.addEventListener('click', attrs[k]);
      else e.setAttribute(k, attrs[k]);
    });
    (children || []).forEach(function (c) { e.appendChild(c); });
    return e;
  }

  var hot = el('div', { 'class': 'hot', title: '' });
  var backdrop = el('div', { 'class': 'backdrop' });
  var panel = el('div', { 'class': 'panel' });
  root.appendChild(hot);
  root.appendChild(backdrop);
  root.appendChild(panel);

  function notify(isOpen) { var a = api(); if (a) a.menu_state(isOpen); }
  function isOpen() { return panel.className.indexOf('show') >= 0; }
  function close() {
    var was = isOpen();
    panel.className = 'panel';
    backdrop.className = 'backdrop';
    panel.textContent = '';
    if (was) notify(false);
  }
  function focusables() {
    return Array.prototype.slice.call(panel.querySelectorAll('button,input'));
  }
  function open(center, focusEl) {
    var was = isOpen();
    panel.className = 'panel show' + (center ? ' center' : '');
    backdrop.className = 'backdrop show';
    if (!was) notify(true);
    setTimeout(function () {
      if (root.activeElement && panel.contains(root.activeElement)) return;
      var f = focusEl || focusables()[0];
      if (f) f.focus();
    }, 60);
  }
  backdrop.addEventListener('click', close);

  var unlocked = false;  // ใส่ PIN ถูกแล้วในรอบนี้ (ปิดเมนูแล้วต้องใส่ใหม่)

  // ---------------------------------------------------------------- PIN
  function showPin(next) {
    panel.textContent = '';
    var input = el('input', { type: 'password', inputmode: 'numeric', autocomplete: 'off' });
    var msg = el('div', { 'class': 'msg' });
    function submit() {
      var a = api(); if (!a) return;
      a.check_pin(input.value).then(function (ok) {
        if (ok) { unlocked = true; next(); }
        else { msg.textContent = 'PIN ไม่ถูกต้อง'; input.value = ''; input.focus(); }
      });
    }
    input.addEventListener('keydown', function (e) { if (e.key === 'Enter') submit(); });
    panel.appendChild(el('h2', { text: 'ใส่ PIN ผู้ดูแล' }));
    panel.appendChild(input);
    panel.appendChild(msg);
    panel.appendChild(el('div', { 'class': 'row' }, [
      el('button', { 'class': 'btn ghost', text: 'ยกเลิก', onclick: close }),
      el('button', { 'class': 'btn primary', text: 'ตกลง', onclick: submit })
    ]));
    open(false, input);
  }

  // ---------------------------------------------------------------- เมนู
  function showMenu() {
    var a = api(); if (!a) return;
    a.get_state().then(function (st) {
      if (st.pin_set && !unlocked) { showPin(showMenu); return; }
      panel.textContent = '';
      panel.appendChild(el('h2', { text: 'เมนู Kiosk' }));
      panel.appendChild(el('button', { 'class': 'btn', text: '⚙️  ตั้งค่า', onclick: showSettings }));
      panel.appendChild(el('button', {
        'class': 'btn',
        text: st.fullscreen ? '🗗  ยกเลิกเต็มจอ' : '⛶  เต็มจอ',
        onclick: function () { a.toggle_fullscreen().then(close); }
      }));
      panel.appendChild(el('button', {
        'class': 'btn', text: '🗕  ย่อโปรแกรม',
        onclick: function () { close(); a.minimize(); }
      }));
      panel.appendChild(el('button', {
        'class': 'btn', text: '🏠  กลับหน้าแรก',
        onclick: function () { close(); goHome(); }
      }));
      var up = st.update;
      if (up && up.has_update) {
        panel.appendChild(el('button', {
          'class': 'btn update', text: '⬆️  อัปเดตเป็น ' + up.latest, onclick: showUpdate
        }));
      } else {
        panel.appendChild(el('button', { 'class': 'btn', text: '🔄  ตรวจสอบอัปเดต', onclick: showUpdate }));
      }
      panel.appendChild(el('button', {
        'class': 'btn danger', text: '⏻  ปิดโปรแกรม',
        onclick: function () { a.exit_app(); }
      }));
      panel.appendChild(el('button', { 'class': 'btn ghost', text: 'ปิดเมนู', onclick: close }));
      panel.appendChild(el('div', { 'class': 'hint', text: 'ลูกศรขึ้น/ลง = เลือก · OK = กด · ย้อนกลับ = ปิดเมนู' }));
      panel.appendChild(el('div', { 'class': 'ver', text: st.app + ' ' + st.version }));
      open(false);
    });
  }

  // ---------------------------------------------------------------- อัปเดต
  function showUpdate() {
    var a = api(); if (!a) return;
    panel.textContent = '';
    panel.appendChild(el('h2', { text: 'อัปเดตโปรแกรม' }));
    var info = el('div', { 'class': 'info', text: 'กำลังตรวจสอบเวอร์ชันล่าสุด...' });
    panel.appendChild(info);
    var row = el('div', { 'class': 'row' });
    panel.appendChild(row);
    open(false);
    Promise.all([a.get_state(), a.check_update()]).then(function (r) {
      var st = r[0], up = r[1];
      row.textContent = '';
      row.appendChild(el('button', { 'class': 'btn ghost', text: 'กลับ', onclick: showMenu }));
      if (up.error) { info.textContent = up.error; return; }
      if (!up.has_update) { info.textContent = 'ใช้เวอร์ชันล่าสุดอยู่แล้ว (' + st.version + ')'; return; }
      info.textContent = 'มีเวอร์ชันใหม่ ' + up.latest + ' (ตอนนี้ ' + st.version + ')\n' +
        'กดอัปเดตแล้วทีวีจะถามยืนยันการติดตั้ง ให้กด "ติดตั้ง" — แอปจะเปิดใหม่เองเมื่อติดตั้งเสร็จ';
      info.style.whiteSpace = 'pre-line';
      row.appendChild(el('button', {
        'class': 'btn primary', text: 'อัปเดตเลย',
        onclick: function () {
          info.textContent = 'กำลังดาวน์โหลด ' + up.latest + ' ...';
          row.textContent = '';
          a.apply_update().then(function (res) {
            if (res && res.ok) { info.textContent = 'กด "ติดตั้ง" ในหน้าต่างที่ขึ้นมา — แอปจะเปิดใหม่เอง'; return; }
            info.textContent = (res && res.error) || 'อัปเดตไม่สำเร็จ';
            row.appendChild(el('button', { 'class': 'btn ghost', text: 'กลับ', onclick: showMenu }));
          });
        }
      }));
    });
  }

  // ---------------------------------------------------------------- ตั้งค่า
  function showSettings() {
    var a = api(); if (!a) return;
    a.get_config().then(function (cfg) {
      panel.textContent = '';
      var url = el('input', { type: 'text', value: cfg.url || '', spellcheck: 'false', autocomplete: 'off' });
      var pin = el('input', { type: 'text', value: cfg.exit_pin || '', inputmode: 'numeric', autocomplete: 'off' });
      var fs = el('input', { type: 'checkbox' }); fs.checked = !!cfg.fullscreen;
      var zoom = el('input', { type: 'checkbox' }); zoom.checked = !!cfg.zoom_disabled;
      var auto = el('input', { type: 'checkbox' }); auto.checked = cfg.autostart !== false;
      var cur = el('input', { type: 'checkbox' }); cur.checked = cfg.cursor_mode !== false;
      var msg = el('div', { 'class': 'msg' });
      function save() {
        var u = url.value.trim();
        if (!/^https?:\/\//i.test(u)) { msg.textContent = 'URL ต้องขึ้นต้นด้วย http:// หรือ https://'; return; }
        a.save_config({ url: u, exit_pin: pin.value.trim(), fullscreen: fs.checked, zoom_disabled: zoom.checked, autostart: auto.checked, cursor_mode: cur.checked })
          .then(function (res) {
            if (res && res.ok) { close(); goHome(); }
            else msg.textContent = (res && res.error) || 'บันทึกไม่สำเร็จ';
          });
      }
      panel.appendChild(el('h2', { text: 'ตั้งค่า Kiosk' }));
      panel.appendChild(el('label', { text: 'URL ของ webapp' }));
      panel.appendChild(url);
      panel.appendChild(el('label', { text: 'PIN ผู้ดูแล สำหรับเปิดเมนูนี้ (เว้นว่าง = ไม่ใช้ PIN)' }));
      panel.appendChild(pin);
      panel.appendChild(el('label', { 'class': 'check' }, [fs, document.createTextNode('เปิดโปรแกรมแบบเต็มจอ')]));
      panel.appendChild(el('label', { 'class': 'check' }, [zoom, document.createTextNode('ปิดการซูมหน้าเว็บ')]));
      panel.appendChild(el('label', { 'class': 'check' }, [auto, document.createTextNode('เปิด Kiosk อัตโนมัติเมื่อเปิดทีวี')]));
      panel.appendChild(el('label', { 'class': 'check' }, [cur, document.createTextNode('ใช้ปุ่มลูกศรรีโมทเลื่อนเคอร์เซอร์ (โหมดเมาส์)')]));
      panel.appendChild(msg);
      panel.appendChild(el('div', { 'class': 'row' }, [
        el('button', { 'class': 'btn ghost', text: 'ยกเลิก', onclick: showMenu }),
        el('button', { 'class': 'btn primary', text: 'บันทึก', onclick: save })
      ]));
      open(true);
    });
  }

  // ปุ่มลูกศรรีโมท: ขึ้น/ลง (และซ้าย/ขวานอกช่องข้อความ) เลื่อนไฮไลต์ · OK/Enter บน checkbox = ติ๊ก
  root.addEventListener('keydown', function (e) {
    if (!isOpen()) return;
    var cur = root.activeElement;
    var list = focusables();
    var i = list.indexOf(cur);
    var isText = cur && cur.tagName === 'INPUT' && (cur.type === 'text' || cur.type === 'password');
    var k = e.key;
    if (k === 'Enter' && cur && cur.type === 'checkbox') { e.preventDefault(); cur.checked = !cur.checked; return; }
    var dir = 0;
    if (k === 'ArrowDown' || (!isText && k === 'ArrowRight')) dir = 1;
    if (k === 'ArrowUp' || (!isText && k === 'ArrowLeft')) dir = -1;
    if (!dir) return;
    e.preventDefault();
    e.stopPropagation();
    if (!list.length) return;
    var n = i < 0 ? 0 : Math.max(0, Math.min(list.length - 1, i + dir));
    list[n].focus();
    list[n].scrollIntoView({ block: 'nearest' });
  }, true);
  window.__kioskOpenMenu = function () { unlocked = false; showMenu(); };
  window.__kioskCloseMenu = function () { close(); };

  hot.addEventListener('click', function (e) { e.preventDefault(); e.stopPropagation(); unlocked = false; showMenu(); });
  window.addEventListener('keydown', function (e) {
    if (e.ctrlKey && e.shiftKey && (e.key === 'Q' || e.key === 'q')) { e.preventDefault(); unlocked = false; showMenu(); }
    if (e.key === 'Escape' && panel.className.indexOf('show') >= 0) close();
  }, true);
})();
