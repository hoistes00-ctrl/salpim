# salpim
baby monitor. shared screen.

## 안드로이드 앱으로 설치하기

`android/` 폴더는 살핌 화면(GitHub Pages)을 그대로 여는 설치형 앱입니다.
화면 내용은 매번 Pages에서 불러오므로 `index.html`을 고치면 앱을 다시 설치하지 않아도 바로 적용됩니다.
앱은 웹만으로는 안 되는 일만 맡습니다: 화면이 꺼져도 계속 지켜보기(포그라운드 서비스), 휴대폰 알림(소리·진동), 화면 켜 두기.

- APK는 GitHub Actions(`android-apk.yml`)가 만들어 릴리스에 올립니다.
  - main: https://github.com/hoistes00-ctrl/salpim/releases/download/android-app/Salpim.apk
  - 시험판(작업 브랜치): https://github.com/hoistes00-ctrl/salpim/releases/download/android-preview/Salpim.apk
- `android/` 아래가 바뀔 때만 APK를 다시 만들면 됩니다.
- 덮어 설치가 되려면 저장소 비밀값 `SALPIM_KEYSTORE_BASE64`, `SALPIM_KEYSTORE_PASSWORD`, `SALPIM_KEY_ALIAS`에 서명 키를 넣어 두세요. 없으면 빌드마다 키가 달라져 지우고 다시 설치해야 합니다.
