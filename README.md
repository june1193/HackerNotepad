# 해커 메모장 (Java Swing)

검정 배경에 초록 형광 글씨(커서 포함)와 `DungGeunMo` 폰트를 사용하는 심플한 메모장입니다.  
`DungGeunMo.ttf` 폰트는 빌드 결과물(JAR) 안에 포함되어, 다른 PC에서 별도 설치 없이 실행할 수 있습니다.

## 기능
- 상단바 `파일 > 저장` (단축키: Ctrl + S)
- 스크롤바 (텍스트 영역을 `JScrollPane`으로 감쌈)
- 폰트 포함 배포 (JAR 내부 `/fonts/DungGeunMo.ttf`)
- 닫기 시 변경사항 저장 여부 확인 팝업
- 창 크기/위치 복원
- 네온 테마(검정 배경, 초록 형광)

## 요구사항
- JDK 8 이상
- Gradle

## 빌드 & 실행
```bash
gradle clean build
java -jar build/libs/hacker-notepad-1.0.0.jar
```

> 참고: `build.gradle`의 `jar` 설정이 루트의 `DungGeunMo.ttf`를 JAR 내부 `fonts/` 폴더로 포함시킵니다.  
> 애플리케이션은 실행 시 `/fonts/DungGeunMo.ttf`를 우선 로드하고, 실패하면 현재 작업 디렉토리의 `DungGeunMo.ttf`를 대체로 시도합니다.


