# DevLog 자동 검사와 운영 배포

Java 21에서 `devlog` 폴더로 이동해 `./gradlew build`를 실행합니다. Windows에서는 `.\gradlew.bat build`를 사용합니다.

GitHub Actions는 테스트용 H2와 Redis 7을 사용합니다. 로컬에서 인증 메일 테스트까지 실행하려면 비어 있는 **테스트 전용** Redis를 127.0.0.1에 띄우고 `DEVLOG_TEST_REDIS_PORT`와 `REDIS_URL`을 해당 포트에 맞춥니다. 운영 Redis는 사용하지 않습니다. CI에서는 Redis 인증 메일 테스트가 누락되거나 건너뛰어지면 실패합니다.

## 배포 순서

1. 변경 사항을 `dev`에 반영하고 GitHub Actions의 **DevLog backend** 검사가 성공했는지 확인합니다. 같은 검사는 `dev`, `main`, `deploy`로 보내는 푸시와 풀 리퀘스트에서 실행됩니다.
2. 검증한 커밋을 그대로 `deploy`로 보냅니다. 예를 들어 `git fetch origin` 후 `git rev-parse origin/dev`가 성공한 검사의 커밋과 같은지 확인하고 `git push origin origin/dev:refs/heads/deploy`를 실행합니다.
3. GitHub의 `deploy` 필수 검사 규칙이 통과하지 않은 커밋의 반영을 차단합니다. 새 커밋을 만들었거나 검사가 실패하면 먼저 `dev`에서 다시 검사합니다. 브랜치가 갈라졌다면 변경을 통합한 다음 검사합니다.
4. `deploy`의 재검사와 Render 배포 결과를 확인합니다. 이 규칙은 GitHub 브랜치 업데이트에 적용됩니다. 호스팅 대시보드에서 임의 커밋을 직접 배포하는 작업은 적용 범위 밖입니다.
