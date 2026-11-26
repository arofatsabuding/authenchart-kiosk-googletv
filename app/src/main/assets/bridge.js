// bridge.js — สร้าง window.pywebview.api ให้ overlay.js (ไฟล์เดียวกับเวอร์ชัน Windows) ใช้ได้บน Android
// ทุกฟังก์ชันคืน Promise เหมือน pywebview และส่งต่อไปที่ KioskBridge.call(ชื่อ, args JSON) ฝั่ง Java
(function () {
  'use strict';
  if (typeof KioskBridge === 'undefined') return;
  if (window.pywebview && window.pywebview.__kiosk) return;
  var api = new Proxy({}, {
    get: function (_t, name) {
      if (typeof name !== 'string' || name === 'then') return undefined;
      return function () {
        var args = Array.prototype.slice.call(arguments);
        return new Promise(function (resolve, reject) {
          // หน่วงนิดหน่อยให้หน้าจอวาดข้อความ "กำลัง..." ก่อน (การเรียก Java เป็นแบบรอผล)
          setTimeout(function () {
            try { resolve(JSON.parse(KioskBridge.call(name, JSON.stringify(args)))); }
            catch (e) { reject(e); }
          }, 30);
        });
      };
    }
  });
  window.pywebview = { api: api, __kiosk: true };
})();
