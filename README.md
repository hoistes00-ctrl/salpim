# salpim
baby monitor. shared screen.

## 안드로이드 앱으로 설치하기

`android/` 폴더는 살핌 화면(GitHub Pages)을 그대로 여는 설치형 앱입니다.
화면 내용은 매번 Pages에서 불러오므로 `index.html`을 고치면 앱을 다시 설치하지 않아도 바로 적용됩니다.
앱은 웹만으로는 안 되는 일만 맡습니다: 화면이 꺼져도 계속 지켜보기(포그라운드 서비스), 휴대폰 알림(소리·진동), 화면 켜 두기.

- APK는 GitHub Actions(`android-apk.yml`)가 만들어 릴리스에 올립니다.
  - https://github.com/hoistes00-ctrl/salpim/releases/download/android-app/Salpim.apk (main에서만 만듦, 시험판 없음)
- `android/` 아래가 바뀔 때만 APK를 다시 만들면 됩니다.
- 덮어 설치가 되려면 저장소 비밀값 `SALPIM_KEYSTORE_BASE64`, `SALPIM_KEYSTORE_PASSWORD`, `SALPIM_KEY_ALIAS`에 서명 키를 넣어 두세요. 없으면 빌드마다 키가 달라져 지우고 다시 설치해야 합니다.

## 아이폰·아이패드 앱 (App Store)

`ios/` 폴더는 안드로이드 앱과 같은 방식의 아이폰·아이패드 앱입니다(Swift, WKWebView). 화면은 매번 GitHub Pages에서 불러오므로 `index.html`을 고치면 앱 업데이트 없이 바로 적용됩니다.
앱이 맡는 일: 휴대폰 알림(앱이 뒤에 있을 때), 화면 켜 두기, 백그라운드에서 소리·연결 유지(오디오 백그라운드 모드), 사진·녹화를 사진 앱(또는 파일 앱 › 살핌)에 저장. 웹 화면에는 `window.SalpimIOS`(안드로이드의 `SalpimAndroid`와 같은 모양)로 연결됩니다.

- 아이폰은 앱이 뒤로 가면 카메라를 멈춥니다. 카메라 기기로 쓸 때는 살핌 화면을 켜 둔 채 두세요(보는 기기는 뒤로 가도 소리·알림 유지).
- **앱스토어 없이 설치**: main에서 Actions가 서명 안 된 `Salpim.ipa`를 릴리스 `ios-app`에 올립니다.
  - https://github.com/hoistes00-ctrl/salpim/releases/download/ios-app/Salpim.ipa
  - PC에 [Sideloadly](https://sideloadly.io/)(또는 AltStore)를 깔고, 아이폰을 USB로 연결한 뒤 이 파일과 자기 Apple ID로 설치합니다. 아이폰 설정 › 일반 › VPN 및 기기 관리에서 개발자를 신뢰, 설정 › 개인정보 보호 및 보안 › 개발자 모드를 켜야 열립니다.
  - 무료 Apple ID는 7일마다 다시 서명해야 합니다(유료 개발자 계정은 1년).
- **설치 없이 쓰기**: 사파리로 살핌 주소를 열고 공유 › 홈 화면에 추가 하면 앱처럼 쓸 수 있습니다(알림도 받음). 다만 화면이 꺼지거나 다른 앱으로 가면 감시가 멈출 수 있습니다.
- Xcode 프로젝트는 [XcodeGen](https://github.com/yonaskolb/XcodeGen)으로 만듭니다: `cd ios && xcodegen generate`.
- GitHub Actions(`ios-app.yml`, macOS)가 `ios/**`가 바뀔 때마다 빌드를 확인합니다.
- main에서 저장소 비밀값 `APPLE_TEAM_ID`, `ASC_KEY_ID`, `ASC_ISSUER_ID`, `ASC_KEY_P8`(App Store Connect API 키, 관리자 권한)이 있으면 서명해서 App Store Connect에 올립니다. 심사 제출은 App Store Connect에서 직접 합니다.
