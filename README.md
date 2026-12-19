# Springboot Project

Spring Boot 학습 및 포트폴리오용 백엔드 프로젝트입니다.
회원 인증(JWT/OAuth2)과 게시판 도메인을 중심으로 DDD 구조로 설계 및 구현합니다.

## 기술 스택

| 구분 | 내용 |
|------|------|
| Language | Java 26 |
| Framework | Spring Boot 4.1.0 |
| Security | Spring Security, JWT, OAuth2 |
| Database | PostgreSQL 18 (운영), H2 (테스트) |
| ORM | Spring Data JPA, QueryDSL |
| Cache | Redis |
| Migration | Flyway (`spring-boot-starter-flyway`) |
| API 문서 | Swagger (springdoc-openapi) |
| Build Tool | Gradle |
| Test | JUnit5 |
| Infra | Docker, Docker Compose, GitHub Actions (CI/CD) |
| Frontend | HTML5, Vanilla JS, CSS (별도 프레임워크 없이 API 동작 검증용 화면) |
| IDE | IntelliJ IDEA Ultimate |
| OS | macOS (Apple Silicon, MacBook Pro M5) |

## 개발 순서

1. **회원가입 / 로그인** (Spring Security, JWT, Redis)
2. **OAuth2 소셜 로그인**
3. **게시판** (JPA, QueryDSL)
4. 테스트 코드 보강 (도메인 개발과 병행)
5. API 문서화 (Swagger)
6. Docker Compose / CI(GitHub Actions) 구성

## 아키텍처 설계 방향

### Domain-First (패키지 바이 피처)

계층(Layer)이 아닌 **도메인(member, auth, board)을 최상위 기준**으로 패키지를 나눕니다.
도메인별로 `presentation / application / domain / infrastructure`를 모두 포함시켜, 하나의 도메인 안에서 대부분의 변경이 끝나도록 구성합니다.

- 도메인 수가 늘어나도 코드가 한 폴더(예: `application`)에 뒤섞이지 않음
- 도메인별 응집도가 높아 추후 모듈 분리(멀티 모듈), 서비스 분리 시에도 유리
- "계층 중심" 구조보다 DDD 철학(도메인을 우선)에 더 부합

> 참고: 계층을 최상위로 두는 Layer-First(`application/queryservice`, `domain/model/entity` 등으로 전체 도메인을 한 계층 폴더에 묶는 방식)도 가능하지만, 도메인이 3개 이상으로 늘어나는 이번 프로젝트에서는 Domain-First가 더 적합하다고 판단해 채택했습니다.

### CQRS 스타일 적용

각 도메인의 `application` 계층 내부에서 **Command(변경)와 Query(조회)의 책임을 분리**합니다. (별도 DB 분리가 아닌, 서비스 레이어의 책임 분리 수준으로 적용)

- 회원가입 같은 Command는 검증/저장 로직에 집중
- 게시판 목록 조회 같은 Query는 QueryDSL 기반 동적 조건/페이징에 집중
- 게시판(`board`) 도메인의 게시글 목록 조회에 적용을 완료했고, 다른 도메인으로 점진 확장 예정

### Mapper를 통한 presentation ↔ application 타입 분리

Controller는 `application` 계층의 Service에 presentation의 Request DTO를 직접 전달하지 않고, Service가 반환하는 결과도 presentation의 Response DTO 타입을 그대로 담지 않습니다. `presentation.mapper`의 Mapper가 양방향 변환을 담당합니다.

```
[요청]  Controller → Mapper.toCommand(Request DTO) → Command 객체 → Service
[응답]  Service → CommandResult(순수 값 객체) → Mapper.toResponse(CommandResult) → Response DTO → Controller
```

- Service는 presentation 레이어의 타입(Request/Response DTO)을 전혀 의존하지 않습니다. Command와 CommandResult 모두 `application.command.dto`에 위치한 순수 값 객체입니다.
- API 스펙(Request/Response DTO)이 바뀌어도 Mapper만 수정하면 되고, Service 내부 로직은 영향받지 않습니다.
- "회원가입을 수행하라"는 도메인 의도를 Command 객체 이름으로 명시적으로 드러냅니다. (예: `MemberRegisterCommand`)
- 예: `LoginCommandService.login()`은 `LoginCommandResult`(accessToken, refreshToken 등 순수 값)만 반환하고, 이를 클라이언트 응답 Body로 노출할 `LoginResponse`로 변환하는 책임은 `AuthMapper.toResponse()`가 맡습니다. (refreshToken은 Cookie로 별도 전달되므로 Response DTO에는 포함되지 않습니다.) `TokenReissueCommandService.reissue()` → `ReissueCommandResult` → `ReissueResponse`도 동일한 패턴입니다. `*CommandResult` 타입은 항상 application 내부 표현이며, Controller가 이를 그대로 클라이언트에 응답하지 않습니다.
- `OAuthLoginCommandResult`도 같은 원칙을 따릅니다. `memberId`와 `needsSignup` 플래그만 담은 순수 값 객체이며, `OAuth2LoginSuccessHandler`가 이 결과를 보고 토큰 발급 또는 회원가입 페이지 리다이렉트 중 무엇을 할지 분기합니다.
- 정적 팩토리 메서드의 이름은 record 컴포넌트명과 동일하게 짓지 않습니다. (예: `OAuthLoginCommandResult`의 컴포넌트가 `needsSignup`이라면, 그 값을 채워 반환하는 정적 팩토리 메서드는 `needsSignup()`이 아닌 `signupRequired()`처럼 다른 이름을 사용합니다. 이름이 같으면 자바 컴파일러가 record 컴포넌트의 접근자(accessor)를 재정의하려는 시도로 해석해, 반환 타입이 컴포넌트 타입과 일치해야 한다는 컴파일 에러가 발생합니다.)
- Query 쪽도 동일한 원칙을 적용할 수 있으나, 단순 파라미터 수준인 일부 Query(예: username 중복확인)는 별도 Query 객체 없이 진행하고 있습니다. 게시글 목록 조회처럼 조건이 여러 개인 Query는 `PostSearchCondition` 같은 별도 객체로 분리했습니다.

### Command Service 분리 기준

하나의 Command Service가 여러 유스케이스를 떠안지 않도록, 클래스명을 좁고 구체적인 책임 단위로 짓습니다. (`MemberQueryService` → `MemberAvailabilityQueryService`로 좁힌 것과 같은 원칙)

- 호출 시점이나 부수효과가 다른 유스케이스는 별도 클래스로 분리합니다. 예: 로그인(`LoginCommandService` - 사용자 행위, 실패 카운트/이력 기록 등 부수효과 多)과 토큰 재발급(`TokenReissueCommandService` - 시스템 자동 트리거, 비교적 가벼움)을 하나의 `AuthCommandService`로 묶지 않고 분리했습니다.
- 반대로 `MemberRegisterCommandService`, `MemberEmailCommandService`처럼 도메인 내에서도 책임이 명확히 다른 기능은 처음부터 별도 클래스로 만듭니다.
- `Auth`, `Member`처럼 도메인명을 그대로 딴 포괄적인 이름(`AuthCommandService`, `MemberCommandService`)은 지양합니다.

### 의존성 역전 (DIP)

상위 레이어가 하위 레이어의 구체 구현을 직접 의존하지 않고, `domain.service`(또는 `global`)에 정의된 인터페이스에만 의존하도록 합니다. 실제 구현은 인터페이스를 통해 주입받습니다.

```
application (Service) → domain.service (인터페이스) ← infrastructure (구현체)
```

**1. application ↔ infrastructure**

- Repository가 이 패턴의 대표 예시입니다: `domain.repository`에 인터페이스(`MemberRepository`)를 두고, Spring Data JPA가 런타임에 구현체를 자동 생성합니다.
- 조회 전용 Repository도 동일한 패턴을 따릅니다: `board.domain.repository.PostQueryRepository`(인터페이스) ← `board.infrastructure.repository.querydsl.PostQueryRepositoryImpl`(QueryDSL 구현체). 쓰기(`PostRepository`, Spring Data JPA)와 읽기(`PostQueryRepository`, QueryDSL)를 분리해, QueryDSL 의존이 domain 레이어로 새어나오지 않도록 합니다.
- Redis를 사용하는 부분도 동일하게 적용합니다:
  - `member.domain.service.EmailVerifier` (인터페이스) ← `member.infrastructure.redis.RedisEmailVerifier` (구현체)
  - `auth.domain.service.RefreshTokenManager` (인터페이스) ← `auth.infrastructure.redis.RedisRefreshTokenManager` (구현체)
- 구현체 클래스명은 `Redis{인터페이스명}` 형태로, 어떤 기술로 구현했는지 이름에 드러냅니다.
- `JwtProvider.java`, `AesGcmCryptoService.java`, `EmailHasher.java`는 이 패턴에서 제외하고 application이 직접 의존합니다. 셋 다 외부 저장소나 네트워크 호출 없이, 메모리 안에서 끝나는 순수 알고리즘 계산(JWT 조립/파싱, AES 암복호화, SHA-256 해시)이라 "교체 가능한 외부 자원"이라는 개념 자체가 약하기 때문입니다.
  - 판단 기준: 클래스가 외부 시스템(DB, Redis, 메일 서버 등)과 I/O를 하면 인터페이스로 분리하고, 그렇지 않고 입력을 받아 계산만 해서 반환하면(순수 함수에 가까우면) 직접 의존합니다.
  - 예: `RefreshTokenManager`는 Redis에 값을 저장/조회하므로 분리 대상이지만, 그 안에서 다루는 토큰 문자열 자체를 만들고 검증하는 `JwtProvider`는 순수 계산이라 분리 대상이 아닙니다.

**2. global ↔ 도메인**

`global`은 여러 도메인이 공통으로 의존하는 영역이므로, 특정 도메인의 구체 구현을 직접 알아서는 안 됩니다. (반대로 도메인이 `global`을 아는 것은 자연스러운 방향입니다.)

- `global.config.SecurityConfig`는 인증 필터가 필요하지만, 그 구현이 JWT라는 사실을 직접 알지 않습니다. `global.security.AuthenticationTokenFilterProvider`(인터페이스)에만 의존하고, 실제 구현(`auth.infrastructure.jwt.JwtAuthenticationFilterProvider`)이 `JwtAuthenticationFilter`를 생성해 제공합니다.
- OAuth2 로그인 설정도 동일한 패턴입니다. `SecurityConfig`는 `global.security.OAuthLoginProvider`(인터페이스)에만 의존하고, 실제 구현(`auth.infrastructure.oauth.GoogleOAuthLoginProvider`)이 구글 전용 `CustomOAuth2UserService`와 `OAuth2LoginSuccessHandler`를 묶어 제공합니다. 나중에 카카오 등 다른 제공자를 추가해도 `SecurityConfig`는 수정할 필요가 없습니다 (제공자별 Provider 구현체만 추가).
- 이렇게 하면 인증 방식이 JWT가 아닌 다른 방식으로 바뀌어도 `SecurityConfig`는 수정할 필요가 없습니다.

**적용하지 않는 범위**

- 헥사고날 아키텍처의 `port.in`/`port.out`처럼 Service 계층까지 인터페이스로 한 번 더 추상화하는 패턴은 적용하지 않습니다. (현재 프로젝트 규모에서는 Controller가 Service를 직접 호출하는 구조로 충분하다고 판단)

### Aggregate 설계 원칙

도메인 패키지(`member`, `board`, `auth`) 자체를 Aggregate 경계로 삼고, 각 도메인 안에서 하나의 엔티티를 **Aggregate Root**로 둡니다. 별도의 `aggregate` 패키지를 만들지 않고, 기존 `domain.model.entity` 패키지 안에서 Root 여부를 Javadoc 주석으로 명시하는 방식을 사용합니다.

| Aggregate | Root | 포함 요소 | 불변식 예시 |
|---|---|---|---|
| Member | `Member.java` | Email(VO), Password(VO) | 이메일 인증을 통과한 이메일만 저장 가능, 로그인 실패가 설정 횟수(기본 5회)에 도달하면 잠김, 모든 회원은 username/password를 보유 |
| Post | `Post.java` | `Comment.java` | 게시글 삭제 시 댓글도 함께 삭제(soft delete), 작성자만 게시글/댓글 삭제 가능 |
| SystemConfigGroup | `SystemConfigGroup.java` | `SystemConfigItem.java` | 그룹 자체는 관리자가 화면에서 추가/삭제하지 않음(코드 레벨 정의), 각 항목의 value만 변경 가능 |

> `MemberHistory.java`(로그인/정보변경 이력)는 Member와 연관되지만, "벌어진 사실의 기록"이라는 로그성 데이터 특성상 Member Aggregate에 강하게 종속시키지 않고 `MemberHistoryRepository`를 통해 직접 저장합니다. (Comment처럼 부모 없이는 의미가 없는 종속 관계와는 다름) `MemberOAuth.java`(소셜 로그인 연동 정보)도 동일하게 `MemberOAuthRepository`를 통해 직접 저장합니다.
>
> `auth` 도메인은 별도 JPA Aggregate를 두지 않습니다. Refresh Token은 DB가 아닌 Redis에만 저장하므로(`RefreshTokenManager.java` 인터페이스 + `RedisRefreshTokenManager.java` 구현체), Aggregate Root 개념이 적용되는 영속성 엔티티가 존재하지 않습니다.

**적용 규칙**
1. Repository는 **Aggregate Root 단위로 생성**하는 것을 원칙으로 합니다. 예외적으로 `Comment`는 `Post` 엔티티에 컬렉션(`@OneToMany`)으로 두지 않고 `CommentRepository`로 직접 저장합니다 (게시글을 읽을 때마다 댓글 전체를 로딩하지 않기 위함). 대신 Aggregate 불변식은 board의 Command Service가 지킵니다: 댓글 작성 전 게시글이 살아있는지 확인(`CommentWriteCommandService`), 게시글 삭제 시 댓글 동반 soft delete(`PostWriteCommandService`), 댓글 삭제 시 `postId`까지 일치하는지 확인.
2. 다른 Aggregate를 참조할 때는 **객체 참조 대신 ID 참조**를 사용합니다. (예: `Post.java`, `Comment.java`는 작성자를 `Member.java` 객체가 아닌 `memberId`로 보관 → Aggregate 간 결합도를 낮춤. 게시글 목록 조회 시 작성자명이 필요하면 QueryDSL에서 `member` 테이블을 직접 LEFT JOIN하여 가져오며, 이는 조회 전용 흐름이라 Aggregate 경계 원칙과 충돌하지 않습니다.)
3. 하나의 트랜잭션에서는 **하나의 Aggregate만 수정**하는 것을 원칙으로 합니다.

## 패키지 구조

```
src/main/java/com/hyunsu/springboot
 │
 ├─ member                          # 회원 도메인 (가입, 회원 정보) (Aggregate: Member)
 │   ├─ presentation
 │   │   ├─ controller
 │   │   ├─ mapper                   # MemberMapper.java (Request DTO -> Command 변환)
 │   │   └─ dto
 │   │       ├─ request
 │   │       └─ response                  # UsernameCheckResponse.java, EmailCodeVerifyResponse.java, VerifiedEmailResponse.java, MemberMeResponse.java
 │   ├─ application
 │   │   ├─ command
 │   │   │   ├─ dto                  # MemberRegisterCommand.java, EmailCodeVerifyCommand.java, EmailCodeVerifyCommandResult.java, OAuthLoginCommand.java, OAuthLoginCommandResult.java
 │   │   │   ├─ MemberRegisterCommandService.java
 │   │   │   ├─ MemberEmailCommandService.java
 │   │   │   ├─ AccountLockService.java   # 계정 잠금/자동 해제 정책 (로그인, 재발급, 구글 로그인 공용)
 │   │   │   └─ OAuthLoginCommandService.java   # 소셜 로그인 시 회원 조회/연동 처리 (신규 회원은 가입시키지 않고 결과만 반환)
 │   │   └─ query
 │   │       ├─ MemberAvailabilityQueryService.java   # 아이디 등 중복확인
 │   │       ├─ MemberMeQueryService.java               # 로그인한 본인 정보 조회
 │   │       └─ VerifiedEmailQueryService.java          # 이메일 인증 완료 토큰으로 이메일 조회 (구글 가입 진입 시)
 │   ├─ domain
 │   │   ├─ model
 │   │   │   ├─ entity                  # Member.java (Aggregate Root), MemberHistory.java, MemberOAuth.java
 │   │   │   └─ vo                      # Role, MemberStatus, MemberHistoryType, OAuthProvider 등 값 객체
 │   │   ├─ repository               # MemberRepository.java, MemberHistoryRepository.java, MemberOAuthRepository.java (인터페이스, Spring Data JPA가 구현)
 │   │   └─ service                  # EmailVerifier.java, EmailSender.java (인터페이스 - infrastructure 구현을 application이 직접 의존하지 않도록 추상화)
 │   └─ infrastructure
 │       ├─ repository                # Repository 구현체 (JPA, 현재는 Spring Data JPA 자동 구현이라 비어있음)
 │       ├─ redis
 │       │   └─ RedisEmailVerifier.java   # EmailVerifier의 Redis 구현체 (이메일 인증코드 발급/검증, 인증 완료 토큰 관리)
 │       └─ mail
 │           ├─ EmailSenderConfig.java   # spring.mail.host 유무에 따라 아래 구현체 중 하나를 등록
 │           ├─ SmtpEmailSender.java     # EmailSender의 SMTP 구현체 (실제 메일 발송)
 │           └─ LoggingEmailSender.java  # EmailSender의 로그 출력 구현체 (SMTP 없이 로컬 개발할 때)
 │
 ├─ board                           # 게시판 도메인 (Aggregate: Post)
 │   ├─ presentation
 │   │   ├─ controller               # PostController.java (게시글 목록/상세/작성/수정/삭제, 댓글 작성/삭제, 작성 가능 구분 목록)
 │   │   ├─ mapper                   # PostMapper.java (Request -> Command, Result -> Response 변환, 카테고리 라벨/"내 글인지" 계산)
 │   │   └─ dto
 │   │       ├─ request               # PostWriteRequest.java, CommentCreateRequest.java
 │   │       └─ response              # PostListItemResponse.java, PostDetailResponse.java, CommentResponse.java, PostCategoryResponse.java, IdResponse.java
 │   ├─ application
 │   │   ├─ command
 │   │   │   ├─ dto                  # PostWriteCommand.java, CommentCreateCommand.java
 │   │   │   ├─ PostWriteCommandService.java       # 게시글 작성/수정/삭제 (카테고리 권한, 작성자 본인 확인, 댓글 동반 삭제)
 │   │   │   ├─ CommentWriteCommandService.java    # 댓글 작성/삭제 (게시글 존재 확인, 작성자 본인 확인)
 │   │   │   └─ PostViewCountCommandService.java   # 조회수 증가 (원자적 UPDATE)
 │   │   └─ query
 │   │       ├─ dto                  # PostListResult, PostSearchCondition, PostSearchType, PostDetailResult, CommentResult
 │   │       ├─ PostListQueryService.java     # 게시글 목록 조회
 │   │       └─ PostDetailQueryService.java   # 게시글 상세 + 댓글 목록 조회
 │   ├─ domain
 │   │   ├─ model
 │   │   │   ├─ entity
 │   │   │   │   ├─ Post.java            # Aggregate Root
 │   │   │   │   └─ Comment.java          # Post에 종속 (CommentRepository로 저장, 불변식은 Command Service가 보장)
 │   │   │   └─ vo
 │   │   │       └─ PostCategory.java      # 게시글 카테고리 enum (NOTICE/FREE/QNA). V7부터 DB(공통코드) 대신 enum으로 관리
 │   │   ├─ repository               # PostRepository.java(쓰기, Spring Data JPA), PostQueryRepository.java(읽기 인터페이스), CommentRepository.java
 │   │   └─ service
 │   └─ infrastructure
 │       └─ repository
 │           └─ querydsl
 │               └─ PostQueryRepositoryImpl.java   # PostQueryRepository의 QueryDSL 구현체. member 테이블 INNER JOIN(작성자명), 댓글 수 서브쿼리, 공지 상단 고정 정렬, 검색 대상별 조건, 상세/댓글 조회
 │
 ├─ auth                            # 인증/인가 (로그인, 토큰, OAuth2)
 │   ├─ presentation
 │   │   ├─ controller               # AuthController.java (로그인, 토큰 재발급)
 │   │   ├─ mapper                   # AuthMapper.java (Request DTO <-> Command/CommandResult <-> Response DTO 양방향 변환)
 │   │   └─ dto
 │   │       ├─ request               # LoginRequest.java
 │   │       └─ response              # LoginResponse.java, ReissueResponse.java
 │   ├─ application
 │   │   ├─ command
 │   │   │   ├─ dto                  # LoginCommand.java, LoginCommandResult.java, ReissueCommandResult.java
 │   │   │   ├─ LoginCommandService.java          # 로그인 처리
 │   │   │   ├─ TokenReissueCommandService.java    # Access Token 재발급 처리
 │   │   │   └─ LogoutCommandService.java           # Redis의 Refresh Token 삭제
 │   ├─ domain
 │   │   └─ service                  # RefreshTokenManager.java (인터페이스 - JPA 엔티티는 없지만, Redis 접근을 추상화)
 │   └─ infrastructure
 │       ├─ jwt
 │       │   ├─ JwtProvider.java                       # 토큰 생성/검증
 │       │   ├─ JwtAuthenticationFilter.java            # 매 요청마다 Authorization 헤더 검증
 │       │   └─ JwtAuthenticationFilterProvider.java     # global.security.AuthenticationTokenFilterProvider의 JWT 구현체
 │       ├─ redis
 │       │   └─ RedisRefreshTokenManager.java   # RefreshTokenManager의 Redis 구현체 (key: memberId 기준)
 │       └─ oauth
 │           ├─ CustomOAuth2UserService.java       # 구글 등으로부터 사용자 정보 수신 (Spring Security 표준 확장점)
 │           ├─ OAuth2LoginSuccessHandler.java      # 인증 성공 시 회원 조회/연동 처리 후, 기존 회원이면 JWT 발급, 신규면 회원가입 페이지로 리다이렉트
 │           └─ GoogleOAuthLoginProvider.java        # global.security.OAuthLoginProvider의 구글 구현체
 │
 ├─ common                          # 설정값 관리 도메인 (Aggregate: SystemConfigGroup)
 │   ├─ presentation
 │   │   ├─ controller               # AdminConfigController.java (/api/admin/configs - ADMIN 전용)
 │   │   ├─ mapper                   # SystemConfigMapper.java
 │   │   └─ dto                      # SystemConfigUpdateRequest.java, SystemConfigGroupResponse.java
 │   ├─ application
 │   │   ├─ command
 │   │   │   └─ SystemConfigUpdateCommandService.java   # 그룹 단위 일괄 수정 (하나라도 잘못되면 전체 롤백)
 │   │   └─ query
 │   │       ├─ SystemConfigQueryService.java   # 설정 화면용 조회
 │   │       └─ SystemConfigReader.java         # 다른 도메인이 설정값을 읽는 창구 (값이 잘못되면 기본값으로 대체)
 │   └─ domain
 │       ├─ model
 │       │   ├─ entity                  # SystemConfigGroup.java (Aggregate Root - 설정 페이지 좌측 메뉴 단위), SystemConfigItem.java (key-value 설정 항목)
 │       │   └─ vo                      # ConfigValueType.java (TEXT/LIST), SystemConfigKey.java (코드가 쓰는 설정 키와 허용 범위/기본값)
 │       └─ repository               # SystemConfigGroupRepository.java, SystemConfigItemRepository.java (인터페이스, Spring Data JPA가 구현)
 │
 ├─ global                          # 전역 공통 영역
 │   ├─ config
 │   │   ├─ properties                # JwtProperties.java, CryptoProperties.java, AuthCookieProperties.java (hyunsu.* 커스텀 설정 바인딩)
 │   │   └─ (Security, JPA, Redis, Swagger, QueryDSL 등 설정 클래스)
 │   ├─ security
 │   │   ├─ AuthenticationTokenFilterProvider.java   # 인증 필터 제공 인터페이스 (구체 구현은 auth가 담당)
 │   │   ├─ OAuthLoginProvider.java                   # OAuth2 로그인 구성요소 제공 인터페이스 (구체 구현은 auth가 담당)
 │   │   ├─ JwtAuthenticationEntryPoint.java          # 미인증 요청에 ApiResponse 포맷으로 401 응답
 │   │   └─ JwtAccessDeniedHandler.java               # 권한 부족 요청에 ApiResponse 포맷으로 403 응답
 │   ├─ exception
 │   │   ├─ GlobalExceptionHandler.java    # @RestControllerAdvice, 공통 예외 처리
 │   │   ├─ CustomErrorController.java      # 404 등 미처리 에러를 화면/API 경로별로 분기 응답
 │   │   ├─ ErrorCode.java                 # 에러 코드 Enum
 │   │   ├─ CustomException.java           # 커스텀 예외 베이스
 │   │   └─ ErrorResponse.java              # 에러 응답 공통 포맷
 │   └─ common
 │       ├─ response                  # 공통 API 응답 포맷 (ApiResponse.java 등)
 │       └─ util                     # IpAddressResolver.java (요청 IP 추출, 여러 도메인에서 공통 사용)
 │
 └─ SpringbootApplication
```

> 도메인별 커스텀 예외(예: `MemberNotFoundException.java`)는 각 도메인의 `domain` 패키지 안에 두고, `global.exception`의 `CustomException.java`를 상속받는 구조로 통일합니다. 전역에서 잡아 처리하는 부분(`GlobalExceptionHandler.java`)만 `global`에 둡니다.

## 데이터베이스 설계

### ERD 개요

```
member (1) ──< (N) member_history
member (1) ──< (N) member_oauth
member (1) ──< (N) post
post   (1) ──< (N) comment
member (1) ──< (N) comment
```

### member (회원)

| 컬럼 | 타입 | 설명 |
|---|---|---|
| id | BIGSERIAL | PK |
| username | VARCHAR(20) | 로그인 아이디 (영문/숫자 4~20자, 평문, UNIQUE, NOT NULL) |
| password | VARCHAR(100) | BCrypt 단방향 암호화 (실제 60자 고정, NOT NULL) |
| email | VARCHAR(255) | AES-GCM 양방향 암호화된 이메일 (복호화하여 표시/발송에 사용) |
| email_hash | VARCHAR(64) | 이메일 SHA-256 해시 (검색/중복확인용, UNIQUE) |
| role | VARCHAR(20) | 회원 권한 (USER, ADMIN) |
| status | VARCHAR(20) | 계정 상태 (ACTIVE: 정상, LOCKED: 잠김, WITHDRAWN: 탈퇴) |
| login_fail_count | SMALLINT | 로그인 연속 실패 횟수 (설정값 `LOGIN_MAX_FAIL_COUNT` 도달 시 자동 LOCKED) |
| locked_at | TIMESTAMP | 로그인 실패로 잠긴 시각 (LOCKED인데 NULL이면 자동 해제 대상 아님) |
| created_at / updated_at | TIMESTAMP | 등록일 / 수정일 |
| deleted_at | TIMESTAMP | 탈퇴 처리 시각 (soft delete) |

> `email_verified` 컬럼을 별도로 두지 않습니다. 회원가입과 이메일 변경 모두 "이메일 인증 통과 후에만 DB에 저장"되는 흐름으로 설계되어, DB에 저장된 이메일은 항상 인증된 상태이기 때문에 별도 플래그가 불필요합니다.

> **`username`, `password` 정책 변경 이력 (V3 → V6)**: V3 마이그레이션에서는 구글 등 소셜 로그인만으로 가입하는 회원(아이디/비밀번호 없는 OAuth 전용 계정)을 허용하기 위해 두 컬럼을 nullable로 변경했습니다. 이후 "게시판이 핵심 기능인 서비스에서 아이디/비밀번호 없는 계정은 운영상 부자연스럽다"고 판단해 정책을 바꾸었고, V6 마이그레이션에서 다시 `NOT NULL`로 복구했습니다. 현재는 구글 로그인 시 DB에 일치하는 회원이 없으면 **회원을 자동 생성하지 않고 회원가입 페이지로 리다이렉트**하여, 사용자가 아이디/비밀번호를 직접 입력해 가입을 완료합니다. (이메일은 구글에서 이미 검증되었으므로 이메일 인증 단계만 스킵합니다.) 자세한 흐름은 아래 OAuth2 소셜 로그인 흐름 섹션 참고.

### member_oauth (소셜 로그인 연동 정보)

회원과 소셜 로그인(Google 등) 계정의 연동 정보를 별도 테이블로 관리합니다. `member` 테이블 자체의 회원가입/로그인 로직을 거의 건드리지 않고 소셜 로그인을 추가할 수 있으며, 한 회원이 여러 provider를 연동하는 것도 자연스럽게 표현할 수 있습니다.

| 컬럼 | 타입 | 설명 |
|---|---|---|
| id | BIGSERIAL | PK |
| member_id | BIGINT | FK → member.id |
| provider | VARCHAR(20) | 소셜 로그인 제공자 (GOOGLE 등) |
| provider_id | VARCHAR(255) | 제공자가 발급하는 사용자 고유 식별자 (구글: `sub`) |
| created_at | TIMESTAMP | 연동 시각 |

- `UNIQUE(provider, provider_id)` 제약으로 같은 소셜 계정의 중복 가입을 DB 레벨에서 방지합니다.

### member_history (회원 이력)

로그인 이력과 회원정보 변경 이력을 하나의 테이블에서 `type` 컬럼으로 구분합니다.

| 컬럼 | 타입 | 설명 |
|---|---|---|
| id | BIGSERIAL | PK |
| member_id | BIGINT | FK → member.id |
| type | VARCHAR(20) | 이력 유형 (LOGIN, MODIFY) |
| success | BOOLEAN | LOGIN 전용 - 성공 여부 |
| field_name | VARCHAR(50) | MODIFY 전용 - 변경된 필드명 |
| description | VARCHAR(255) | 이력 상세 설명 |
| ip_address | VARCHAR(45) | 요청 IP (IPv6 고려) |
| created_at | TIMESTAMP | 발생 시각 |

### post (게시글) / comment (댓글)

게시판 핵심 테이블입니다. `post`가 Aggregate Root이며, `comment`는 `post_id`로 종속됩니다. 둘 다 soft delete(`deleted_at`)로 삭제를 처리합니다.

| 컬럼 (post) | 타입 | 설명 |
|---|---|---|
| id | BIGSERIAL | PK |
| member_id | BIGINT | FK → member.id (작성자) |
| category | VARCHAR(50) | 게시글 구분 코드값. `PostCategory` enum(NOTICE/FREE/QNA)의 name()이 저장됨 (아래 "게시글 카테고리" 섹션 참고) |
| title | VARCHAR(200) | 제목 |
| content | TEXT | 내용 |
| view_count | INTEGER | 조회수 |
| created_at / updated_at | TIMESTAMP | 등록일 / 수정일 |
| deleted_at | TIMESTAMP | 삭제 시각 (soft delete) |

| 컬럼 (comment) | 타입 | 설명 |
|---|---|---|
| id | BIGSERIAL | PK |
| post_id | BIGINT | FK → post.id |
| member_id | BIGINT | FK → member.id (작성자) |
| content | VARCHAR(1000) | 내용 |
| created_at / updated_at | TIMESTAMP | 등록일 / 수정일 |
| deleted_at | TIMESTAMP | 삭제 시각 (soft delete) |

> 게시글 목록 조회 시 작성자명, 댓글 수는 QueryDSL로 `member` 테이블을 INNER JOIN하거나 서브쿼리로 계산해서 가져오며, `post`/`comment` 테이블 자체에는 비정규화된 값을 두지 않습니다. 카테고리명(라벨)은 DB 조인이 아닌 `PostCategory` enum 매핑으로 가져옵니다 (아래 "게시글 카테고리" 섹션 참고). `member` 테이블과의 조인은 V6부터 INNER JOIN을 사용합니다 - `post.member_id`는 FK로 `member.id`를 항상 가리키고, V6 이후 모든 회원이 username을 보유하므로(OAuth 전용 무자격 가입 경로 제거) 작성자가 없는 게시글은 존재할 수 없다는 보장을 쿼리에서도 명확히 표현하기 위함입니다.

### 게시글 카테고리 (post.category)

게시글 카테고리(공지/자유/질문)는 `board.domain.model.vo.PostCategory` enum으로 관리합니다. `post.category` 컬럼(VARCHAR)에는 이 enum의 `name()`이 그대로 저장됩니다.

```java
NOTICE("공지", adminOnly = true)
FREE("자유", adminOnly = false)
QNA("질문", adminOnly = false)
```

- `adminOnly`는 해당 카테고리에 글을 쓸 수 있는 권한이 관리자로 제한되는지를 나타냅니다. `PostCategory`는 `member` 도메인의 `Role`을 직접 참조하지 않습니다 — Aggregate 설계 원칙(도메인 간 결합 최소화)에 따라, "관리자 전용인지" 여부만 board 도메인 스스로 표현하고, 실제 작성자의 `Role`과 비교해 작성 가능 여부를 판단하는 책임은 `PostWriteCommandService`가 집니다. `PostController`가 JWT 권한(`ROLE_ADMIN`)으로 관리자 여부를 판단해 `PostWriteCommand.admin`으로 넘깁니다.
- `isNotice()`는 게시글 목록 조회 시 공지 여부를 판단하는 데 사용됩니다. 목록 상단에는 최신 공지를 설정값 `NOTICE_MAX_COUNT`개까지만 고정하고, 나머지 공지는 일반 글처럼 날짜순에 섞어 보여줍니다.
- 카테고리명(라벨)이 필요한 응답(`PostListItemResponse.categoryName`)은 QueryDSL 쿼리 단계에서 DB 조인으로 가져오지 않고, `PostMapper`가 `PostCategory.valueOf(코드값).getLabel()`로 변환해 채웁니다. 즉 "원시 데이터(코드값) 조회"와 "표시용 라벨 변환"의 책임이 분리되어 있습니다.

### 설정값 관리 (system_config_group / system_config_item)

운영 중 자주 바뀔 수 있는 정책성 숫자/목록 값(로그인 실패 허용 횟수, 공지 최대 노출 개수, 페이지 크기 선택지 등)을 코드 재배포 없이 관리자가 직접 수정할 수 있도록 하는 설정 페이지의 데이터 구조입니다.

**이전 설계(공통코드, V4)를 폐기한 이유**

V4에서는 `code_group`/`code`(그룹+코드 분리형 공통코드) 테이블로 "관리자가 자유롭게 코드를 추가"하는 유연한 구조를 의도했습니다. 그러나 다음 두 가지 한계를 직접 확인하고 V7에서 전면 개편했습니다.

1. **코드를 추가해도 결국 그 코드를 사용하는 로직은 개발자가 작성해야 합니다.** 관리자가 새 코드 row를 추가한다고 해서 그 코드를 인식하는 화면/로직이 저절로 생기지 않습니다. "자유롭게 추가 가능"이라는 장점이 실질적으로 의미가 없었습니다. (이 프로젝트에서 사이드바 메뉴를 DB화할지 검토하다가, 동일한 함정(메뉴 row를 추가해도 그 URL의 실제 화면/기능은 별도로 개발해야 함)이 재현된다는 점을 확인하고 사이드바 메뉴는 DB화하지 않기로 결정한 것도 같은 맥락입니다.)
2. **단일 설정값(예: `NOTICE_MAX_COUNT = 5`)을 표현하기 부적합했습니다.** `code` 테이블은 "선택지 목록"(드롭다운 등)을 표현하기 위한 구조이지, key-value 설정을 위한 구조가 아니었습니다.

**현재 설계 (V7)**

```
system_config_group (Aggregate Root)  -- 설정 페이지 좌측 메뉴(타이틀) 단위. 예: 로그인, 게시판
       │
       └──< system_config_item        -- 그룹에 속한 개별 설정 항목(key-value)
```

| 테이블 | 컬럼 | 설명 |
|---|---|---|
| system_config_group | group_code (PK) | 그룹 코드 (예: LOGIN, BOARD) |
| | label | 좌측 메뉴에 표시될 이름 (예: 로그인, 게시판) |
| | sort_order | 메뉴 정렬 순서 |
| | enabled | 비활성화 시 메뉴 미노출 |
| system_config_item | config_key (PK) | 설정 키 (예: LOGIN_MAX_FAIL_COUNT) |
| | group_code (FK) | 소속 그룹 |
| | label | 설정 화면에 표시될 항목 설명 (예: 로그인 실패 허용 횟수) |
| | value | 설정값. TEXT는 단일 값("5"), LIST는 콤마 구분 값("10,20,50,100") |
| | value_type | TEXT 또는 LIST - 관리자 화면에서 입력 UI(단일 텍스트 입력 vs 목록 입력)를 결정 |
| | sort_order | 그룹 내 항목 정렬 순서 |

**`system_config_group`은 "관리자가 화면에서 자유롭게 추가하는 대상"이 아닙니다.** 새 그룹이 늘어나는 시점은 새로운 설정 카테고리가 코드 레벨에서 추가되는 시점(예: "이메일" 그룹 신설)이며, 이때 항상 마이그레이션이 함께 따릅니다. 화면에서 관리자가 직접 수정할 수 있는 것은 각 `system_config_item`의 `value` 하나뿐입니다. 이 점이 V4 공통코드 설계와의 핵심적인 차이입니다 - "코드/그룹을 자유롭게 추가"하는 기능 자체를 없애고, "이미 정의된 항목의 값만 안전하게 바꾸는" 기능으로 범위를 좁혔습니다.

**초기 설정 항목 (V7 마이그레이션 데이터)**

| group_code | config_key | label | value | value_type |
|---|---|---|---|---|
| LOGIN | LOGIN_MAX_FAIL_COUNT | 로그인 실패 허용 횟수 | 5 | TEXT |
| LOGIN | LOGIN_LOCK_MINUTES (V8 추가) | 계정 잠금 시간(분) | 30 | TEXT |
| BOARD | NOTICE_MAX_COUNT | 공지 최대 노출 개수 | 5 | TEXT |
| BOARD | POST_PAGE_SIZE_OPTIONS | 페이지 크기 선택지 | 10,20,50,100 | LIST |

`SystemConfigItem` 엔티티는 `changeValue(String)` 메서드 하나만 변경 진입점으로 열어둡니다(setter 없음). 키별 허용 범위와 기본값은 `SystemConfigKey` enum이 관리합니다.

| 키 | 허용 값 | 적용되는 곳 |
|---|---|---|
| LOGIN_MAX_FAIL_COUNT | 1~100 | 로그인 실패 시 계정 잠금 기준 |
| LOGIN_LOCK_MINUTES | 1~1440 | 잠긴 계정이 자동으로 풀리기까지의 시간(분) |
| NOTICE_MAX_COUNT | 0~50 | 게시글 목록 상단에 고정할 최신 공지 개수 |
| POST_PAGE_SIZE_OPTIONS | 1~100 숫자, 최대 10개 | 게시글 목록의 페이지 크기 선택지 (첫 번째 값이 기본) |

- 저장할 때 공백/중복을 제거하고 정렬합니다. (예: `" 50, 10,10"` → `10,50`)
- DB 값이 없거나 잘못되어 있어도 로그인 같은 핵심 기능이 멈추지 않도록, `SystemConfigReader`가 기본값으로 대체하고 경고 로그를 남깁니다.
- 새 설정 항목은 **마이그레이션(INSERT)과 `SystemConfigKey`에 함께** 추가합니다.

**관리자 설정 페이지 (`/settings`)**

왼쪽에서 그룹을 고르면 그 그룹의 항목이 입력 폼으로 나오고, 저장은 그룹 단위로 한 번에 합니다. 하나라도 잘못된 값이면 전체가 저장되지 않습니다.

| API | 설명 |
|---|---|
| `GET /api/admin/configs` | 그룹과 항목 전체 조회 |
| `PUT /api/admin/configs/{groupCode}` | 그룹 단위 일괄 수정 (`{ "values": { "설정키": "값" } }`) |

접근 제한은 `SecurityConfig`가 `/api/admin/**`를 ADMIN 권한으로 막는 것이 기준입니다. 사이드바 메뉴 숨김과 비관리자를 `/main`으로 보내는 처리는 화면 편의입니다.

### 개인정보 암호화 전략

이메일 등 민감정보를 암호화하면서도 검색/중복확인 기능을 유지하기 위해 다음 방식을 적용합니다.

| 목적 | 방식 | 컬럼 | 구현 |
|---|---|---|---|
| 화면 표시, 메일 발송 | AES-GCM 양방향 암호화 (복호화 가능) | `email` | `AesGcmCryptoService.java` (global.security.crypto) |
| 검색, 중복확인 | SHA-256 결정적 해시 (동일 입력 → 동일 출력, 복호화 불가) | `email_hash` | `EmailHasher.java` (global.security.crypto) |
| 비밀번호 검증 | BCrypt 단방향 해시 | `password` | Spring Security `BCryptPasswordEncoder` |

- 이메일 원문은 AES-GCM으로 암호화하여 저장하고, 화면에 보여주거나 메일을 발송할 때만 복호화합니다.
- 암호화는 매번 무작위 IV를 사용하므로, 같은 이메일이라도 저장될 때마다 다른 암호문이 생성됩니다.
- 회원가입 중복확인, 로그인 시 이메일 기반 조회, 구글 로그인 시 기존 회원 식별 등은 모두 `email_hash`(SHA-256)로 처리하여, 원문을 복호화하지 않고도 빠르게 검색할 수 있습니다.
- `email_hash`는 단방향이므로 DB가 유출되더라도 해시만으로는 원본 이메일을 복원할 수 없습니다.
- 비밀번호는 검색이 필요 없는 정보이므로 BCrypt 단방향 암호화만 적용합니다.
- 암호화/해시에 사용하는 키와 salt는 `application-local.yml`의 `crypto.*` 값으로 관리하며, Git에는 포함되지 않습니다.

### 이메일 인증 검증 (회원가입)

화면(JS)의 "인증 완료" 상태만 믿으면 `POST /api/members/signup`을 직접 호출해 인증 없이 남의 이메일로 가입할 수 있습니다. 그래서 서버가 **이메일 인증 완료 토큰**으로 직접 확인합니다.

```
[일반 가입]  인증코드 발송 → POST /api/members/email/verify-code 성공 → 응답으로 verificationToken 발급
[구글 가입]  OAuth2LoginSuccessHandler가 구글이 검증한 이메일로 verificationToken 발급 → /signup?token=...
                         ↓ (두 경로 모두 같은 토큰)
POST /api/members/signup { username, password, email, emailVerificationToken }
  → MemberRegisterCommandService: 토큰이 가리키는 이메일 == 요청 email 인지 확인 → 가입 → 토큰 삭제(1회용)
```

- 토큰은 Redis에 `email-verified-token:{UUID} → 이메일` 형태로 30분간 저장됩니다 (`RedisEmailVerifier`).
- 토큰이 없거나 만료되면 `MEMBER_005`, 다른 이메일로 받은 토큰이면 `MEMBER_004`로 거부합니다.
- 아이디 중복 등으로 가입이 실패하면 토큰을 남겨두어, 아이디만 바꿔 다시 시도할 때 재인증이 필요 없습니다.
- 인증 여부를 "이메일 기준 표시(email-verified:{이메일})"가 아닌 토큰으로 관리하는 이유: 이메일 기준이면 피해자가 인증을 마친 직후~가입 전 사이에 제3자가 같은 이메일로 먼저 가입할 수 있습니다. 토큰은 인증을 통과한 브라우저만 가지고 있습니다.

### 인증코드 발송 / 남용 방지

- 인증코드는 **메일로만** 전달하고 API 응답에는 담지 않습니다. (`POST /api/members/email/send-code`는 성공 여부만 응답)
- 발송은 `member.domain.service.EmailSender` 인터페이스로 추상화했습니다.
  - `spring.mail.host`가 설정되어 있으면 `SmtpEmailSender`가 실제로 메일을 보냅니다.
  - 설정이 없으면 `LoggingEmailSender`가 서버 로그에 코드를 출력합니다 (SMTP 계정 없이 로컬에서 개발할 때). 앱 시작 시 경고 로그로 알립니다.
- 같은 이메일로는 **1분에 한 번만** 발송할 수 있습니다 (Redis `SET NX`, 초과 시 `429 MEMBER_006`). 화면의 60초 쿨다운과 별개로 서버가 직접 막아, API를 반복 호출해 남에게 메일을 퍼붓는 것을 방지합니다.
- 인증코드를 **5회 연속 틀리면 코드를 폐기**합니다. 6자리 숫자는 100만 가지뿐이라 횟수 제한이 없으면 3분 안에 무차별 대입이 가능하기 때문입니다. 폐기 후에는 코드를 다시 발송해야 합니다.

### 계정 잠금 정책

- 로그인 실패 시 `login_fail_count`를 1씩 증가시킵니다.
- `login_fail_count`가 설정값 `LOGIN_MAX_FAIL_COUNT`(기본 5)에 도달하면 `status`를 `LOCKED`로 변경합니다.
- 실패 횟수와 이력은 예외가 발생해도 커밋되어야 하므로, `LoginCommandService`에 `noRollbackFor = CustomException.class`를 지정합니다. (지정하지 않으면 로그인 실패 예외와 함께 롤백되어 잠금이 동작하지 않습니다)
- 로그인 성공 시 `login_fail_count`를 0으로 초기화합니다.
- 잠긴 지 설정값 `LOGIN_LOCK_MINUTES`(기본 30분)가 지나면 자동으로 풀립니다. 별도 스케줄러 없이, 시간이 지난 뒤 처음 로그인하거나 토큰을 재발급할 때 해제합니다.
- 잠긴 동안의 시도는 잠금 시간을 늘리지 않습니다. 풀린 뒤에는 실패 횟수를 0부터 다시 셉니다.
- 로그인, 토큰 재발급, 구글 로그인이 모두 `AccountLockService`의 같은 기준을 씁니다. 구글 로그인 중 잠긴 계정이면 `/?loginError=locked`로 보내 안내합니다.
- `locked_at`이 NULL인 LOCKED 계정(DB에서 직접 잠근 경우)은 자동으로 풀리지 않습니다.

## 인증 / 보안 아키텍처

### Spring Security + JWT

- 모든 API는 `/api`로 시작하는 것을 규칙으로 합니다. (화면 요청과 API 요청을 경로로 구분하기 위함)
- `JwtAuthenticationFilter.java`가 매 요청마다 `Authorization: Bearer {token}` 헤더를 검증해 `SecurityContext`에 인증 정보(memberId, role)를 채웁니다.
- 인증 실패 시 `JwtAuthenticationEntryPoint.java`가 Spring Security 기본 응답 대신, 프로젝트 공통 `ApiResponse.java` 포맷으로 401을 응답합니다.
- 비밀번호는 `BCryptPasswordEncoder`로 단방향 암호화합니다.

### 화면 vs API 에러 응답 분기

- `/api/**` 요청 중 발생한 에러(404 포함) → `ApiResponse.fail()` JSON 응답
- 그 외(화면) 요청 중 발생한 에러 → `404.html` 등 정적 에러 페이지로 forward
- `CustomErrorController.java`가 `/error` 요청을 가로채어, 원래 요청 경로(`/api/**` 여부)에 따라 응답 형식을 분기합니다.

### Controller 응답 타입 규칙

- 헤더 조작이 필요 없는 일반 API는 `ApiResponse<T>`를 그대로 반환합니다. (예: `MemberController`, `PostController`)
- 쿠키 설정, 커스텀 헤더 추가 등 응답 헤더를 직접 다뤄야 하는 API는 `ResponseEntity<ApiResponse<T>>`로 감싸서 반환합니다. (예: `AuthController.login()` - Refresh Token을 `Set-Cookie` 헤더로 내려줘야 함)
- Refresh Token 쿠키의 `Secure` 속성은 `hyunsu.auth.cookie.secure` 프로퍼티로 프로필별 분기합니다. 로컬/개발(HTTP) 환경은 `false`, 운영(HTTPS) 환경은 `true`로 설정합니다. (HTTPS가 아닌 환경에서 `Secure` 쿠키는 브라우저가 저장하지 않으므로 로컬 테스트가 깨지는 것을 방지)

### 커스텀 설정 네임스페이스

프로젝트에서 직접 정의한 설정값(JWT 시크릿, 암호화 키, 쿠키 정책 등)은 `spring.*`, `server.*` 같은 Spring 표준 네임스페이스와 섞이지 않도록, 모두 `hyunsu.*` 네임스페이스 아래에 둡니다.

```yaml
hyunsu:
  jwt:
    secret: ...
    access-token-validity-minutes: 30
    refresh-token-validity-days: 14
  crypto:
    aes:
      secret: ...
      salt: ...
    hash:
      salt: ...
  auth:
    cookie:
      secure: false
```

각 설정 그룹은 `global.config.properties` 패키지의 `@ConfigurationProperties` 클래스(`JwtProperties.java`, `CryptoProperties.java`, `AuthCookieProperties.java`)로 타입 안전하게 바인딩되며, 필요한 곳에서 생성자 주입으로 사용합니다. (개별 `@Value` 주입 대신 이 방식을 우선합니다.)

## 화면(정적 파일) 구조

### 폴더 구조

```
static
 ├─ index.html                    # 로그인 화면 (Spring Boot Welcome Page로 자동 서빙되므로 루트 유지)
 ├─ html
 │   ├─ error
 │   │   └─ 404.html
 │   ├─ auth
 │   │   ├─ signup.html
 │   │   └─ oauth-success.html
 │   ├─ admin
 │   │   ├─ main.html
 │   │   ├─ settings.html          # /settings (관리자 설정)
 │   │   └─ board
 │   │       ├─ list.html          # /board
 │   │       ├─ detail.html        # /board/{id}
 │   │       └─ write.html         # /board/write, /board/{id}/edit (작성/수정 공용)
 ├─ css
 │   ├─ common.css                # 전역 공통 스타일 (배경, 폼, 버튼 등)
 │   └─ admin
 │       └─ admin-layout.css       # 관리자 페이지 전용 탑바/사이드바 스타일
 └─ js
     ├─ common
     │   ├─ common.js              # 전역 공통 (fetchWithAuth, tryReissue)
     │   ├─ background.js          # 우주 배경 캔버스 애니메이션
     │   └─ modal.js                # 전역 공통 모달 (alert/confirm 대체, 레이어 팝업)
     ├─ login.js                  # index.html 전용
     ├─ auth
     │   ├─ signup.js              # 일반 가입 + 구글 OAuth 리다이렉트 진입(이메일 자동입력/인증 스킵) 처리
     │   └─ oauth-success.js
     └─ admin
         ├─ admin-layout.js        # 관리자 공통 레이아웃(탑바+사이드바) 주입
         ├─ main.js                # admin/main.html 전용
         ├─ settings.js            # 관리자 설정
         └─ board
             ├─ board-common.js    # 게시판 공통 (로그인 확인, API 호출, 날짜 포맷)
             ├─ board-list.js      # 목록 (검색 조건을 URL 쿼리스트링에 유지)
             ├─ board-detail.js    # 상세, 수정/삭제, 댓글
             └─ board-write.js     # 작성/수정
```

`index.html`만 `static` 루트에 두는 이유는 Spring Boot의 Welcome Page 자동 설정(`static/index.html`을 `/`로 자동 서빙)을 그대로 활용하기 위함입니다. 나머지 화면은 `html/` 폴더 아래 성격별 하위 폴더(`error`, `auth`, `admin`)로 분리합니다. `ViewController.java`가 깔끔한 URL(`/signup`, `/oauth/success`, `/main`)을 실제 파일 경로로 forward합니다.

### 전역 공통 모달 (alert / confirm 대체)

브라우저 기본 `alert()`/`confirm()` 대신, 디자인을 통일한 레이어 팝업 모달을 전역 공통 컴포넌트로 사용합니다.

```html
<script src="/js/common/modal.js"></script>
```

```js
Modal.alert('회원가입이 완료되었습니다.');
Modal.alert('이미 가입된 이메일입니다.', { type: 'error' });

Modal.confirm('정말 삭제하시겠습니까?', () => {
    // 확인 클릭 시 실행할 콜백
}, { danger: true });
```

- `type`: `info`(기본) / `error` / `success`로 메시지 성격을 구분합니다.
- `Modal.confirm()`은 확인/취소 버튼을 표시하고, `danger: true`이면 확인 버튼을 강조 색상으로 표시합니다. (삭제 등 위험한 액션용)
- ESC 키 또는 오버레이(바깥 영역) 클릭으로도 닫을 수 있으며, `confirm`의 경우 이는 취소로 처리됩니다.
- 메시지는 `textContent`로만 주입해 XSS를 방지합니다.
- 스타일은 `modal.js`가 최초 1회 `<style>` 태그를 동적으로 주입하는 방식이라, 별도 CSS 파일 링크 없이 스크립트 한 줄로 사용할 수 있습니다.

### 관리자(admin) 영역 공통 레이아웃

로그인 후 진입하는 `admin/*` 페이지들은 탑바(상단)와 사이드바(좌측 메뉴)를 모든 페이지에서 동일하게 유지합니다. 페이지 본문(콘텐츠)만 페이지마다 다릅니다.

```
admin/*.html
 ├─ <div id="adminLayout"></div>   <- 빈 컨테이너만 둠
 └─ <main class="admin-content">   <- 페이지별 실제 콘텐츠
```

`js/admin/admin-layout.js`가 페이지 로드 시 `#adminLayout`에 탑바/사이드바 HTML을 채워 넣습니다. 메뉴 추가나 이름 변경 등 레이아웃 수정은 이 파일 한 곳만 고치면 모든 `admin/*` 페이지에 자동 반영됩니다.

- **SPA처럼 내부 콘텐츠만 JS로 바꿔치기하지 않습니다.** 사이드바 메뉴는 `<a href="...">`(진짜 링크)로 구현되어, 클릭하면 브라우저가 실제로 URL을 이동합니다. 그래야 새로고침 시에도 항상 같은 페이지가 그대로 다시 열리고, URL이 주소창에 정확히 노출됩니다.
- 비활성(아직 구현되지 않은) 메뉴는 `enabled: false`로 표시되며, 클릭이 동작하지 않는 자리표시자로만 렌더링됩니다. (예: COMMUNICATION)
- 로그아웃 버튼도 레이아웃에 포함되어 모든 `admin/*` 페이지에서 동일하게 동작합니다. (`auth.application.command.LogoutCommandService` 호출)
- 탑바 우측의 사용자 표시 텍스트는 레이아웃이 직접 채우지 않고, `window.setAdminUserLabel(text)` 전역 함수를 통해 각 페이지 스크립트가 채웁니다. (레이아웃은 "틀"만, 콘텐츠는 페이지가 책임지는 역할 분리)

## 주요 기능

### 회원 / 인증
- 회원가입 (이메일 인증 포함)
- 로그인 (JWT 발급 / 재발급)
- OAuth2 소셜 로그인 (기존 회원 로그인/계정 통합. 신규 사용자는 회원가입 페이지로 안내)
- Redis 기반 ID 채번
- Redis 기반 이메일 인증코드 발급 및 만료 처리 (TTL)
- 인증코드 메일 발송 (SMTP, 미설정 시 서버 로그 출력), 재발송 1분 제한, 5회 오입력 시 코드 폐기
- 회원가입 시 이메일 인증 여부 서버 검증 (인증 완료 토큰)
- 로그인 실패가 설정 횟수(기본 5회)에 도달하면 계정 잠금

### 게시판
- 게시글 목록 조회 (QueryDSL, 공지 상단 고정, 댓글 수/조회수/작성자/카테고리명 표시, 페이지네이션)
- 게시글 작성/상세/수정/삭제 (공지는 관리자만, 수정/삭제는 작성자 본인만, 삭제 시 댓글도 soft delete)
- 댓글 작성/삭제 (게시글 Aggregate에 종속, 삭제는 작성자 본인만)
- 조회수 (상세 조회 시 원자적 UPDATE로 증가, 수정 화면 진입 시에는 증가하지 않음)
- QueryDSL 기반 검색 / 동적 조건 처리 (구분 필터, 제목/내용/제목+내용/작성자 검색)

| API | 설명 |
|---|---|
| `GET /api/posts?categoryCode=&searchType=&keyword=&page=&size=` | 목록 (searchType: `TITLE`/`CONTENT`/`TITLE_CONTENT`/`AUTHOR`) |
| `GET /api/posts/categories` | 작성 가능한 구분 (공지는 관리자에게만) |
| `GET /api/posts/{id}?increaseView=true` | 상세 + 댓글 (`mine`: 내 글 여부) |
| `POST /api/posts` / `PUT /api/posts/{id}` / `DELETE /api/posts/{id}` | 작성 / 수정 / 삭제 |
| `POST /api/posts/{id}/comments` / `DELETE /api/posts/{id}/comments/{commentId}` | 댓글 작성 / 삭제 |

## 인증 / 토큰 전략

| 토큰 | 저장 위치 | 만료 | 비고 |
|------|-----------|------|------|
| Access Token | 클라이언트 메모리 (응답 바디 전달) | 짧게 (15~30분) | `Authorization: Bearer` 헤더로 전송 |
| Refresh Token | Redis (서버) + HttpOnly Cookie (클라이언트) | 길게 (1~2주) | XSS 방지, 서버에서 강제 만료/폐기 가능 |

- Redis에 Refresh Token을 저장해 로그아웃/강제 만료 시 즉시 무효화 처리
- Refresh Token Redis key는 `memberId` 기준(`refresh-token:{memberId}`)으로, 한 회원당 유효한 토큰이 항상 하나만 존재합니다. 재로그인 시 기존 토큰을 덮어써 **중복 로그인을 방지**합니다.
- Refresh Token은 HttpOnly + Secure + SameSite=Strict 쿠키로 전달해 XSS 방어
- "로그인 상태 유지(remember me)" 옵션은 현재 도입하지 않았습니다. Refresh Token이 이미 14일짜리 자동 로그인 연장 역할을 하고 있어, 체크박스 없이도 사실상 로그인이 유지됩니다. 향후 "체크 해제 시 브라우저 종료와 함께 로그아웃(세션 쿠키)" 형태로 재도입을 검토 중입니다.
- 1차로 기본 Access/Refresh 분리 구조를 구현하고, 이후 Refresh Token Rotation(재사용 탐지 포함) 적용 예정

### 토큰 재발급 흐름

Access Token이 만료(401)되었을 때, 화면(JS)에서 페이지 이동마다 무조건 재발급을 시도하지 않고, **실제로 401을 받은 시점에만** 재발급을 시도합니다. (Reactive 방식)

```
1. fetchWithAuth()로 보호된 API 호출 (Authorization 헤더에 Access Token 자동 포함)
2. 서버가 401 응답 (Access Token 만료/무효)
3. 클라이언트가 자동으로 POST /api/auth/reissue 호출 (Refresh Token은 쿠키로 자동 전송)
4. 서버: Refresh Token 유효성(JWT 검증 + Redis 저장값 일치) 확인 후 새 Access Token 발급
5. 클라이언트가 새 Access Token으로 원래 요청을 재시도
6. 재발급마저 실패하면(Refresh Token도 만료/무효) 로그인 페이지로 강제 이동
```

- `static/js/common/common.js`의 `fetchWithAuth()`가 이 흐름을 캡슐화합니다. 인증이 필요한 화면 API 호출은 `fetch` 대신 이 함수를 사용합니다.
- 재발급 로직(`tryReissue()`) 자체도 `common.js`에 공통 함수로 두어, `fetchWithAuth()`의 401 처리와 페이지 진입 시 로그인 여부 확인(아래 항목) 양쪽에서 재사용합니다.
- 로그인 페이지(`/`) 진입 시에도 `tryReissue()`를 호출해, 이미 로그인된 상태(Refresh Token이 유효함)라면 로그인 폼을 보여주지 않고 바로 `/main`으로 리다이렉트합니다. (`static/js/login.js`)
- 재발급 시 Refresh Token은 재사용하며 쿠키를 다시 갱신하지 않습니다 (Rotation 미적용 - 향후 적용 예정).

### OAuth2 소셜 로그인 흐름 (Google)

Spring Security의 OAuth2 Login 기능을 사용합니다. 기본적으로 세션 기반 로그인을 전제로 하지만, 이 프로젝트는 JWT를 사용하므로(`STATELESS`) 인증 성공 직후 흐름을 가로채 우리 JWT를 발급합니다.

구글 로그인은 **"이미 가입된 회원의 로그인 수단"**으로만 동작하며, DB에 일치하는 회원이 없으면 회원을 자동 생성하지 않고 회원가입 페이지로 안내합니다. (V6 정책 변경 - 자세한 배경은 위 member 테이블 설명 참고)

```
1. 사용자가 "구글로 로그인" 버튼 클릭 → /oauth2/authorization/google로 이동
2. 구글 로그인 페이지에서 인증 → 구글이 /login/oauth2/code/google로 콜백
3. CustomOAuth2UserService가 구글로부터 사용자 정보(email, sub) 수신
4. OAuth2LoginSuccessHandler가 OAuthLoginCommandService.login()으로 회원 조회 처리
   - (provider, providerId)로 기존 연동(member_oauth)이 있으면 그 회원으로 처리 → 5-A로 진행
   - 연동이 없지만 같은 이메일의 기존(로컬) 회원이 있으면, 그 회원에 연동만 추가(계정 통합) → 5-A로 진행
   - 둘 다 없으면(DB에 일치하는 회원이 전혀 없음) 회원을 생성하지 않고 needsSignup=true 결과만 반환 → 5-B로 진행
5-A. 기존 회원 (needsSignup=false):
   - Access/Refresh Token 발급, Refresh Token은 Redis 저장 + Cookie 설정 (로그인 API와 동일한 방식)
   - Access Token을 쿼리 파라미터로 실어 /oauth/success로 리다이렉트
   - /oauth/success 페이지(JS)가 쿼리 파라미터에서 Access Token을 꺼내 메모리에 저장하고,
     보안을 위해 history.replaceState()로 URL에서 토큰 흔적을 제거
5-B. 신규 사용자 (needsSignup=true):
   - JWT는 발급하지 않고, 구글이 검증한 이메일로 "이메일 인증 완료 토큰"을 발급(EmailVerifier, TTL 30분)해
     회원가입 페이지(/signup?token={UUID}&emailVerified=true&source=google)로 리다이렉트
     (이메일은 URL에 노출되지 않음. 이전에는 Base64로 인코딩해 URL에 담았으나 디코딩하면 평문이 드러나 변경)
   - signup.js가 source=google을 감지하면: POST /api/members/email/verified로 토큰에 해당하는 이메일을 받아
     input에 채워 readOnly로 잠그고, 이메일 인증코드 발송/입력 영역을 숨기고 인증완료 배지로 교체
   - 사용자는 아이디/비밀번호만 입력하면 회원가입을 완료할 수 있음 (이메일 인증 단계는 구글 인증으로 대체)
   - 회원가입 요청에는 이 토큰을 함께 보내며, 서버는 일반 가입과 동일하게 토큰으로 이메일 인증 여부를 검증
     (아래 "이메일 인증 검증" 참고)
   - 이렇게 가입이 완료되면 이후 동일한 구글 계정으로 다시 로그인 시 emailHash로 매칭되어 4번의
     "이메일 일치 → 연동 추가" 경로를 타게 됨 (단, member_oauth 연동 자체는 가입 시점이 아니라
     다음 구글 로그인 시점에 비로소 생성됨)
```

- `OAuthLoginCommandService`는 로컬 로그인(`LoginCommandService`)의 비밀번호 검증, 로그인 실패 카운트 등의 정책을 적용하지 않습니다. OAuth 인증 자체가 이미 신뢰할 수 있는 외부 인증이기 때문입니다.
- `OAuthLoginCommandResult`는 `memberId`(기존 회원이면 채워짐)와 `needsSignup`(신규 가입 필요 여부) 두 값만 담은 순수 값 객체입니다. 정적 팩토리 메서드는 `of(memberId)` / `signupRequired()`로, record 컴포넌트명(`needsSignup`)과 겹치지 않도록 이름을 분리했습니다.
- 화면단: `static/index.html`의 Google 버튼 클릭 시 `login.js`가 `/oauth2/authorization/google`로 이동시킵니다. `/oauth/success`는 `ViewController.java`가 `static/html/auth/oauth-success.html`로 forward하며, 해당 페이지의 `static/js/auth/oauth-success.js`가 토큰 처리를 담당합니다.

## 실행 방법

### 빠른 실행 (Docker만 있으면 됨)

Java, PostgreSQL, Redis를 설치하지 않고 앱까지 한 번에 실행합니다.

```bash
./init-env.sh                                  # 최초 1회: 무작위 비밀값으로 .env 생성
docker compose --profile app up -d --build --wait
```

`http://localhost:8080`으로 접속합니다. 메일 설정이 없으면 회원가입 인증코드는 앱 로그에 출력됩니다.

```bash
docker compose logs app | grep 인증코드        # 인증코드 확인
docker compose --profile app down              # 종료 (데이터 유지)
docker compose --profile app down -v           # 종료 + 데이터 삭제
```

- 포트가 겹치면 `.env`의 `DB_PORT`, `REDIS_PORT`, `APP_PORT`를 바꿉니다.
- 구글 로그인과 메일 발송은 `.env`의 해당 항목을 채우면 동작합니다.
- `.env`의 암호화 값(`HYUNSU_CRYPTO_*`)을 바꾸면 기존 회원의 이메일을 복호화할 수 없으므로 잘 보관합니다.
- 이미지에는 실행 파일만 들어가며, `application-local.yml`과 `.env`는 포함되지 않습니다 (`.dockerignore`).

개발할 때는 아래처럼 DB/Redis만 띄우고 앱은 IDE에서 실행합니다.

### 1. 인프라 실행

#### 방법 A. 로컬 수동 구동 (현재 개발 환경)

PostgreSQL과 Redis를 Homebrew로 설치 후, 서비스 자동 등록 없이 수동으로 기동/종료합니다.

**PostgreSQL**
```bash
# 기동
pg_ctl -D /opt/homebrew/var/postgresql@18 start

# 종료
pg_ctl -D /opt/homebrew/var/postgresql@18 stop

# 접속 확인
psql postgres
```

**Redis**
```bash
# 기동
redis-server

# 또는 백그라운드로
redis-server --daemonize yes

# 접속/동작 확인 (PONG 응답이 오면 정상)
redis-cli ping
```

#### 방법 B. Docker Compose

PostgreSQL, Redis만 한번에 실행합니다. (`.env` 없이도 됩니다)

```bash
docker compose up -d --wait
```

`application-local.yml`에는 아래처럼 입력합니다. (`.env`를 만들었다면 그 안의 `DB_*` 값을 사용)

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/develop_hs
    username: springboot
    password: springboot
```

> 방법 A로 이미 실행 중이면 포트(5432, 6379)가 겹치므로 먼저 종료합니다. 두 방법의 DB 데이터는 서로 별개입니다.

### 2. 환경 설정

`application-local.yml.example`을 참고하여 `application-local.yml`을 생성하고, DB / Redis / JWT / 이메일 발송 관련 정보를 입력합니다.

#### JWT 시크릿 생성

`application-local.yml`의 `jwt.secret` 값은 직접 생성한 무작위 문자열을 사용해야 합니다. (예시 값을 그대로 사용하지 않습니다.)

```bash
# macOS 기본 내장 OpenSSL 사용
openssl rand -base64 48
```

생성된 값을 `application-local.yml`에 아래와 같이 입력합니다.

```yaml
hyunsu:
  jwt:
    secret: { 위에서 생성한 값 }
    access-token-validity-minutes: 30
    refresh-token-validity-days: 14
```

#### 메일 발송 (SMTP) 설정 (선택)

설정하지 않으면 인증코드가 메일 대신 서버 로그에 출력됩니다 (`[메일 미발송 - 로컬 개발용] 인증코드: ...`). 실제로 메일을 보내려면 `application-local.yml`에 추가합니다. (Gmail은 계정 비밀번호가 아닌 [앱 비밀번호](https://myaccount.google.com/apppasswords)를 사용)

```yaml
spring:
  mail:
    host: smtp.gmail.com
    port: 587
    username: { 보내는 Gmail 주소 }
    password: { 앱 비밀번호 16자리 }
    properties:
      mail.smtp.auth: true
      mail.smtp.starttls.enable: true

hyunsu:
  mail:
    from: { 보내는 Gmail 주소 }
    service-name: hyunsu   # 메일 제목 앞에 붙는 이름
```

#### 개인정보 암호화 키 생성

`application-local.yml`의 `hyunsu.crypto.*` 값(이메일 AES 암호화, SHA-256 해시에 사용)도 직접 생성한 무작위 문자열을 사용해야 합니다.

```bash
# 아래 명령어를 3번 실행해 서로 다른 값 3개를 생성합니다.
openssl rand -base64 32
```

생성된 값 3개를 각각 `application-local.yml`에 입력합니다.

```yaml
hyunsu:
  crypto:
    aes:
      secret: { 1번째로 생성한 값 }
      salt: { 2번째로 생성한 값 }
    hash:
      salt: { 3번째로 생성한 값 }
```

> 주의: `hyunsu.crypto.*` 값은 한 번 정해서 회원 데이터를 저장한 이후에는 변경하면 안 됩니다. 값을 바꾸면 기존에 암호화/해시 처리된 이메일을 복호화하거나 검색할 수 없게 됩니다.

#### Google OAuth2 클라이언트 설정

[Google Cloud Console](https://console.cloud.google.com/)에서 OAuth 클라이언트 ID를 발급받아야 합니다.

1. 프로젝트 생성 (또는 기존 프로젝트 사용)
2. **API 및 서비스 → OAuth 동의 화면**
- User Type: 외부(External)
- 테스트 사용자에 본인 Google 계정 추가 (테스트 상태에서는 등록된 테스트 사용자만 로그인 가능)
3. **API 및 서비스 → 사용자 인증 정보 → OAuth 클라이언트 ID 만들기**
- 애플리케이션 유형: 웹 애플리케이션
- 승인된 리디렉션 URI: `http://localhost:8080/login/oauth2/code/google`
4. 발급된 클라이언트 ID / 클라이언트 보안 비밀번호를 `application-local.yml`에 입력합니다. (Spring Security OAuth2 Client 표준 네임스페이스이므로 `hyunsu.*`가 아닌 `spring.security.oauth2.*`를 그대로 사용합니다.)

```yaml
spring:
  security:
    oauth2:
      client:
        registration:
          google:
            client-id: { 발급받은 클라이언트 ID }
            client-secret: { 발급받은 클라이언트 보안 비밀 }
            scope:
              - email
              - profile
```

> Google OAuth 클라이언트 발급 및 테스트 모드 사용은 무료입니다. 결제 계정 등록이 필요하지 않으며, 테스트 사용자로 등록한 계정(최대 100명)만 로그인 가능한 상태로도 포트폴리오 시연에는 충분합니다.

> 로컬 환경에서는 실제 메일 발송 대신 콘솔 로그 출력 또는 MailHog 같은 로컬 SMTP 서버를 사용해 이메일 인증 흐름을 테스트할 수 있습니다.

### 3. 빌드 및 실행

```bash
./gradlew bootRun
```

### 4. API 문서 확인

```
http://localhost:8080/swagger-ui/index.html
```

## 테스트 전략

```bash
./gradlew test
```

PostgreSQL, Redis, 메일 서버 없이 실행됩니다. `test` 프로필이 H2 메모리 DB(PostgreSQL 호환 모드)에 운영과 같은 Flyway 마이그레이션을 적용하며, 개발 DB(`application-local.yml`)는 사용하지 않습니다.

| 종류 | 대상 |
|---|---|
| 통합 테스트 (`IntegrationTest` 상속) | HTTP 요청부터 DB까지 실제 흐름: 로그인/재발급/로그아웃, 회원가입, 구글 로그인 이후 처리, 게시판, 관리자 설정, 권한, 에러 응답 |
| 단위 테스트 | Command Service 규칙, 설정값 검증, JWT, 암호화, Redis 구현체의 TTL/횟수 제한, 메일 발송 |

- 통합 테스트에는 `@Transactional`을 붙이지 않습니다. 바깥 트랜잭션이 있으면 서비스의 커밋/롤백이 실제와 달라져, "예외와 함께 저장 내용이 롤백되는" 버그를 놓치기 때문입니다. 대신 매 테스트 전에 데이터를 비웁니다.
- H2는 PostgreSQL과 완전히 같지 않고 Redis도 메모리 구현체로 대체하므로, DB 고유 기능이나 Redis 연결 자체는 실제 앱으로 확인합니다.

## CI/CD

[`.github/workflows/ci.yml`](.github/workflows/ci.yml)이 PR과 `master` push마다 빌드와 전체 테스트를 자동 실행합니다.

- 테스트가 H2 메모리 DB를 쓰므로 DB/Redis나 비밀값 설정 없이 실행됩니다.
- 실패하면 실행 결과 페이지의 Artifacts에서 테스트 리포트(`test-report`)를 내려받아 원인을 볼 수 있습니다.
- 배포(CD)는 아직 구성하지 않았습니다.

## 개발 현황

- [x] DB 마이그레이션 (Flyway) 적용 - 회원/회원이력 테이블
- [x] 패키지 구조 (Domain-First + CQRS) 적용
- [x] 공통 응답 포맷 (ApiResponse) 구현
- [x] 공통 예외 처리 (GlobalExceptionHandler, CustomException, ErrorCode)
- [x] 화면/API 에러 응답 분기 (CustomErrorController, 404 페이지)
- [x] JPA/Redis/QueryDSL/Swagger 설정
- [x] Spring Security + JWT 필터 골격 구현
- [x] Aggregate 설계 원칙 적용 (Member - Aggregate Root, Role/MemberStatus VO 분리)
- [x] 아이디 중복확인 API
- [x] 이메일 인증코드 발송/검증 API (Redis 기반)
- [x] 이메일 AES-GCM 암호화 + SHA-256 해시 검색 구현
- [x] 회원가입 API
- [x] 로그인 API (JWT 발급, Refresh Token Redis 저장 + HttpOnly Cookie)
- [x] 로그인 실패 5회 시 계정 잠금 처리
- [x] 로그인 이력 기록 (member_history)
- [x] 로그인한 본인 정보 조회 API (/api/members/me)
- [x] 토큰 재발급 API
- [x] 로그아웃 API
- [x] 소셜 로그인 DB 스키마 설계 (member_oauth 테이블)
- [x] OAuth2 소셜 로그인 (Google) 백엔드 구현
- [x] OAuth2 소셜 로그인 화면(/oauth/success, 구글 로그인 버튼) 연동
- [x] 전역 공통 모달(alert/confirm) 컴포넌트 구현
- [x] OAuth 정책 변경: 구글 로그인은 기존 회원 로그인 전용으로 제한, 신규 사용자는 회원가입 페이지로 리다이렉트
- [x] V6 마이그레이션: member.username/password NOT NULL 복구 (OAuth 전용 무자격 가입 경로 제거)
- [x] Board-Comment Aggregate 설계 적용
- [x] 게시판 DB 스키마 설계 (post, comment - soft delete, 공지 정렬)
- [x] board 도메인 엔티티 (Post, Comment, PostRepository, CommentRepository)
- [x] 게시글 목록 API (QueryDSL, 페이지네이션, 공지 상단 고정, 댓글 수/작성자/카테고리명 표시)
- [x] 게시글 카테고리를 PostCategory enum으로 전환 (공지/자유/질문, adminOnly 속성 보유, member.Role 비의존)
- [x] V7 마이그레이션: code/code_group 테이블 폐기, system_config_group/system_config_item 신설
- [x] SystemConfigGroup/SystemConfigItem 엔티티 및 Repository 구현
- [x] 설정값 조회/수정 API (Query/Command Service, Controller) - 그룹 단위 일괄 수정
- [x] LoginCommandService가 로그인 실패 허용 횟수를 하드코딩 대신 LOGIN_MAX_FAIL_COUNT 설정값에서 읽도록 변경
- [x] 관리자 설정 페이지 화면 (좌측 그룹 메뉴 + key-value 입력 폼, ADMIN 전용 접근 제어)
- [x] 게시글 상세 API
- [x] 게시글 작성/수정/삭제 API (PostCategory.adminOnly 기준 작성 권한 검증 포함)
- [x] 댓글 작성/삭제 API
- [x] 게시판 화면 (목록 실데이터 연동, 상세, 작성/수정)
- [ ] 댓글 수정
- [x] 잠긴 계정 자동 해제 (관리자 설정값 LOGIN_LOCK_MINUTES)
- [ ] 인증코드 발송 시 이미 가입된 이메일에 대한 안내 처리
- [ ] Swagger API 문서 보강 (각 API에 어노테이션 추가)
- [x] 테스트 코드 작성
- [x] Docker Compose 환경 구성 (DB/Redis, 앱 포함 실행)
- [x] GitHub Actions CI 구성 (빌드/테스트)
- [ ] 배포(CD) 구성

## 참고

- 도서: 신선영, 『스프링 부트 4 개발자 되기 + AI: 자바 편』
- 책의 권장 환경(Java 25, H2)보다 최신 버전(Java 26, PostgreSQL)을 적용하여 실무 환경에 가깝게 구성했습니다.