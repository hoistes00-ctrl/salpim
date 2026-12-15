import Foundation

/// 웹 화면(index.html)에 넣는 window.SalpimIOS.
/// 안드로이드 앱의 window.SalpimAndroid와 같은 이름·같은 모양으로 맞춰서 index.html이 똑같이 쓰게 한다.
/// 아이폰 웹 화면은 앱에 '바로 대답을 받는' 호출을 할 수 없으므로,
/// 대답이 필요한 것(canNotify 등)은 앱이 미리 알려 준 값을 기억해 두었다가 돌려준다.
enum Bridge {
    static func script(version: String) -> String {
        let ver = version.replacingOccurrences(of: "'", with: "")
        return """
        (() => {
          if (window.SalpimIOS) return;
          const post = m => { try { window.webkit.messageHandlers.salpim.postMessage(m); } catch (e) {} };
          let noti = false, active = true, seq = 0;
          window.SalpimIOS = {
            platform: 'ios',
            setWatching(role) { post({ c: 'watch', role: String(role || '') }); },
            notify(title, body, tag) {
              if (!noti || (active && document.visibilityState === 'visible')) return false;
              post({ c: 'notify', title: String(title || ''), body: String(body || ''), tag: String(tag || 'salpim') });
              return true;
            },
            canNotify() { return noti; },
            requestNotify() { post({ c: 'reqNoti' }); },
            keepScreenOn(on) { post({ c: 'screen', on: !!on }); },
            version() { return '\(ver)'; },
            saveBegin(name, mime) { const id = 's' + (++seq) + '_' + Date.now(); post({ c: 'saveBegin', id, name: String(name), mime: String(mime || '') }); return id; },
            saveChunk(id, b64) { post({ c: 'saveChunk', id, b64 }); return true; },
            saveEnd(id) { post({ c: 'saveEnd', id }); return true; },
          };
          window.__salpimNative = (k, v) => {
            if (k === 'noti') { const ch = noti !== !!v; noti = !!v; if (ch) window.dispatchEvent(new Event('salpimnative')); }
            else if (k === 'active') active = !!v;
          };
          // 화면 꺼짐 방지는 앱 기능으로 (웹 화면의 wakeLock은 앱 안에서 믿을 수 없음)
          const held = new Set();
          try {
            Object.defineProperty(navigator, 'wakeLock', { configurable: true, value: { request: async () => {
              const lock = { released: false, type: 'screen', onrelease: null,
                async release() { if (lock.released) return; lock.released = true; held.delete(lock); post({ c: 'screen', on: held.size > 0 }); },
                addEventListener() {}, removeEventListener() {} };
              held.add(lock); post({ c: 'screen', on: true });
              return lock;
            } } });
          } catch (e) {}
        })();
        """
    }
}
