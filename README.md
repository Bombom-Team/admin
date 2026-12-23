<img src="https://raw.githubusercontent.com/Bombom-Team/client/dev/app/app/assets/images/logo.png" width="56" align="left" alt="봄봄 로고" />

# Bombom Admin

봄봄 운영자를 위한 어드민 API 서버 · Java 21 · Spring Boot 3.5

<br clear="left" />

---

## 한눈에 보는 구조

```mermaid
flowchart LR
    OP([운영자]) --> WEB[어드민 웹<br/>client/admin]
    WEB --> API[어드민 서버<br/>Spring Boot]
    API --> DB[(MySQL · RDS)]
    API --> S3[(S3<br/>이미지)]
    API --> MAIL[메일 서버<br/>내부 API]
    API --> AI[Claude API<br/>뉴스레터 정보 자동 입력]
    API --> GH[GitHub API<br/>Flyway 조회 · 해지 스크립트 수정]
    GH -. Actions 빌드 .-> LAMBDA[Lambda · Playwright<br/>구독 자동 해지]
```

## 기능

<table>
<tr>
<td width="50%" valign="top">

**📊 대시보드**<br/>
가입·탈퇴·활성 회원 운영 지표

**👤 회원**<br/>
회원 조회와 관리

**📮 뉴스레터**<br/>
뉴스레터·카테고리·그룹, 지난 글 미리보기

**📝 등록 요청**<br/>
사용자 신청 검토·승인, AI 자동 입력

</td>
<td width="50%" valign="top">

**💬 문의**<br/>
1:1 문의방, 메시지, 이미지

**📢 콘텐츠**<br/>
공지, FAQ, 블로그

**🏃 챌린지·이벤트**<br/>
데일리 가이드, 이벤트 알림 예약

**🛠 운영 도구**<br/>
Flyway 관리, 공휴일, 구독 해지 패턴·스크립트 관리

</td>
</tr>
</table>

## 배포

```mermaid
flowchart LR
    A[server 브랜치 push] --> B[GitHub Actions<br/>빌드·테스트]
    B --> C[Docker 이미지<br/>Amazon ECR]
    C --> D[EC2<br/>Docker Compose]
```

- `server` 브랜치에 push하면 자동 배포돼요. (`lambda-playwright` 소스만 바뀐 push는 제외)
- 롤백은 **Admin Server Deploy** 워크플로를 수동 실행하고 40자리 커밋 SHA를 넣으면 돼요. ECR에 남아 있는 그 커밋의 이미지로 다시 배포해요.

## 팀 자동화

| 자동화 | 하는 일 |
|---|---|
| 리뷰 기한 알림 | 매시간 리뷰 기한이 지난 PR을 찾아 Discord로 알림 ([문서](docs/reviewer-assignment/README.md)) |
| Dev IP 관리 | dev 서버 세션 쿠키용 IP 예외를 워크플로 한 번으로 관리 ([문서](docs/dev-ip-management.md)) |
| PR 체크 | `server`로 가는 PR마다 포맷 검사(Spotless)·테스트 실행 |

## 기술 스택

![Java](https://img.shields.io/badge/Java_21-1D1D1F?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot_3.5-1D1D1F?style=for-the-badge&logo=springboot&logoColor=6DB33F)
![Spring Security](https://img.shields.io/badge/Spring_Security-1D1D1F?style=for-the-badge&logo=springsecurity&logoColor=6DB33F)
![MySQL](https://img.shields.io/badge/MySQL-1D1D1F?style=for-the-badge&logo=mysql&logoColor=4479A1)
![QueryDSL](https://img.shields.io/badge/QueryDSL-1D1D1F?style=for-the-badge)
![AWS](https://img.shields.io/badge/AWS-1D1D1F?style=for-the-badge&logo=amazonwebservices&logoColor=FF9900)
![Docker](https://img.shields.io/badge/Docker-1D1D1F?style=for-the-badge&logo=docker&logoColor=2496ED)
![GitHub Actions](https://img.shields.io/badge/GitHub_Actions-1D1D1F?style=for-the-badge&logo=githubactions&logoColor=2088FF)
