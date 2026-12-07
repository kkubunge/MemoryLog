# MemoryLog — 폰 ↔ PC 메모·이미지 실시간 공유 앱

보안망 환경에서도 외부 클라우드(Firebase/Google Drive 등) 의존 없이, **GitHub 비공개 저장소(`MemoryLog-Data`)**를 동기화 저장소로 활용하여 스마트폰(Android)과 PC(웹) 간 텍스트 메모와 이미지를 안전하게 주고받는 앱입니다.

## 아키텍처

1. **앱 코드 · APK 릴리스 · PC 웹 호스팅 (Public)**: `https://github.com/kkubunge/MemoryLog`
   - 앱 소스 코드, CI 자동 빌드, `latest` APK 릴리스 및 PC 웹(`https://kkubunge.github.io/MemoryLog/`)만 포함됩니다.
   - GitHub 토큰 등 민감한 정보는 공개 저장소 및 APK에 절대 포함되지 않습니다.
2. **메모 · 이미지 데이터 저장소 (Private)**: `kkubunge/MemoryLog-Data`
   - `memos/{memoId}.json`과 `images/{memoId}/{imageId}.jpg` 개별 파일 구조로 저장되어 여러 기기에서 동시에 작성해도 파일 충돌이 발생하지 않습니다.

## 주요 기능

- **Android 앱 (`MemoryLog`)**:
  - 텍스트·태그·고정 핀 메모 작성 및 수정
  - 갤러리 다중 사진 첨부 및 카메라 촬영 (자동 리사이즈·압축)
  - 다른 앱에서 **공유 → MemoryLog**로 텍스트/이미지 바로 저장
  - 첨부 이미지 핀치 줌 확대 및 갤러리 저장
  - **원터치 인앱 업데이트**: GitHub `latest` 릴리스의 새 빌드를 감지해 앱 내에서 기존 데이터를 유지한 채 바로 덮어쓰기 업데이트
- **PC 웹 (`web/` & GitHub Pages)**:
  - 접속 주소: `https://kkubunge.github.io/MemoryLog/` (또는 로컬 `web/MemoryLog_PC열기.bat`)
  - **`Ctrl+V` 클립보드 이미지 즉시 붙여넣기**, 드래그 & 드롭 파일 첨부
  - 30초 자동 동기화 + 창 포커스 복귀 시 동기화
  - **폰 빠른 연결**: `memorylog://setup?data=...` 설정 코드 생성으로 Android 앱에 원클릭/복사 연결

## APK 다운로드 및 업데이트 방법

- **최초 설치**: [최신 릴리스 APK 다운로드](https://github.com/kkubunge/MemoryLog/releases/download/latest/MemoryLog-debug.apk)
- **업데이트**: 최초 1회 설치 이후에는 매번 새로 받지 않고 앱 내 상단 배너 또는 **동기화·설정 → 최신 업데이트 확인**에서 바로 덮어쓰기 업데이트할 수 있습니다.
