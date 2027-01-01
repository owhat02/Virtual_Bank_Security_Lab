# Virtual Bank Security Lab

가상의 은행 서버를 만들고, 직접 공격하고, 남은 로그로 탐지하는 보안 학습 프로젝트입니다.

> **경고: 의도적으로 취약점을 넣는 실습용 서버입니다.** 인터넷에 공개하거나 실제 개인정보를 넣지 마세요. 모든 포트는 `127.0.0.1`에만 열며, 실제 은행과 관련이 없습니다.

## 화면

가상 은행 **SY Bank**입니다. 화면의 이름과 금액은 모두 가짜 데이터입니다.

| 로그인 | 내 통장 |
|---|---|
| ![로그인 화면](docs/images/login.png) | ![총 잔액, 통장, 최근 거래가 있는 홈 화면](docs/images/home.png) |

| 거래내역 | 송금 확인 (계좌 비밀번호가 틀린 경우) |
|---|---|
| ![거래내역 화면](docs/images/account.png) | ![송금 확인 화면](docs/images/transfer-confirm.png) |

## 서비스와 본인 확인

| 서비스 | 본인 확인 |
|---|---|
| 계좌 개설, 계좌 비밀번호 변경, 계좌 해지 | 로그인 비밀번호 |
| 입금, 출금, 송금 | 계좌 비밀번호 4자리 |
| 로그인 비밀번호 변경 | 현재 비밀번호 |

계좌는 잔액 0원으로 열리며, 입금은 가상 ATM에 현금을 넣는 것으로 봅니다. 송금은 받는 사람 이름을 확인한 뒤 계좌 비밀번호를 입력하면 실행됩니다.

## 진행 방식

기본 보안만 갖춘 은행에서 시작해, 공격 → 탐지 → 보고서 → 보완을 반복합니다.

| 순서 | 내용 | 상태 |
|---|---|---|
| 1 | 회원가입·로그인·권한 | 완료 |
| 2 | 계좌 개설·입금·출금·송금·거래내역, 화면 디자인 ([DB 설계](docs/database.md)) | 완료 |
| | 보안 이벤트 로그 | 예정 |
| 3 | Brute Force 실습과 로그인 보호 | 예정 |
| 4 | IDOR 실습과 소유자 확인 | 예정 |
| 5 | SQL Injection 실습과 WAF | 예정 |
| 6 | XSS, Port Scanning 등 | 예정 |

### 실습용 취약점 계획

| 공격 | 일부러 둘 취약점 | 상태 |
|---|---|---|
| Brute Force | 로그인 횟수 제한 없음 | 있음 |
| 계좌 비밀번호 대입 | 4자리인데 틀린 횟수를 세지 않음 | 있음 |
| IDOR | 계좌 조회와 송금에서 소유자를 확인하지 않음 | 있음 |
| SQL Injection | 거래내역 검색어를 SQL에 이어 붙임 | 있음 |
| XSS | 문의 내용을 이스케이프하지 않고 출력 | 예정 |

공격 실습을 마칠 때마다 하나씩 고치고 버전을 남깁니다.

## 실행

필요 항목: Docker Compose

1. `.env.example`을 복사해 `.env`를 만들고 두 비밀번호를 정합니다. `BANK_STAFF_PASSWORD`는 10~64자로 정합니다.
2. 실행한 뒤 http://localhost:8090 에 접속합니다.

   ```bash
   docker compose up -d --build
   ```

고객은 회원가입으로 만들고, 직원은 `admin`(관리자)과 `counselor`(상담원) 계정에 `BANK_STAFF_PASSWORD`로 로그인합니다. 직원 계정은 처음 실행할 때 한 번만 만들어지므로, 나중에 `.env`를 바꿔도 비밀번호는 바뀌지 않습니다.

## 권한

| 화면 | 고객 | 상담원 | 관리자 |
|---|---|---|---|
| 홈 | O | O | O |
| 고객 목록 `/counselor/customers` | X | O | O |
| 전체 회원 `/admin/members` | X | X | O |
| 전체 계좌 `/admin/accounts` | X | X | O |
| 계좌 상세 `/accounts/{번호}` | O | O | O |

계좌 상세는 로그인만 하면 남의 계좌도 열리고, 송금은 계좌 비밀번호만 맞히면 남의 계좌에서도 됩니다. 입금, 출금, 계좌 관리는 본인 계좌만 됩니다. 앞의 두 가지는 IDOR 실습을 위해 일부러 남겨 둔 상태입니다.

## 지금 들어 있는 보안 요소

| 위협 | 방어 |
|---|---|
| DB 유출 시 비밀번호 노출 | 로그인 비밀번호와 계좌 비밀번호를 BCrypt 해시로 저장 (계좌 비밀번호는 4자리라 유출되면 대입으로 찾을 수 있음) |
| 가입 요청에 `role=ADMIN` 끼워 넣기 | 가입 폼이 권한 값을 받지 않고 항상 고객으로 저장 |
| 아이디 존재 여부 추측 | 로그인 실패 응답을 똑같이 처리 (가입 화면의 중복 안내로는 여전히 알 수 있음) |
| 세션 고정 | 로그인할 때 세션 ID 교체 |
| CSRF | 상태를 바꾸는 요청에 토큰 검사 |
| 주소를 직접 입력한 접근 | 서버에서 권한 검사, 규칙이 없는 주소도 로그인 필요 |

로그인과 계좌 비밀번호의 시도 횟수 제한은 아직 없습니다. Brute Force 공격을 먼저 해 본 뒤 추가합니다.

## 테스트

필요 항목: Java 21, Maven. 테스트 DB의 회원은 실행할 때마다 지워집니다.

```bash
docker compose up -d postgres
docker compose exec postgres createdb -U minibank minibank_test   # 처음 한 번만
# DB_PASSWORD 환경변수를 .env의 POSTGRES_PASSWORD와 같게 설정한 뒤
mvn -f bank/pom.xml test
```

## 사용한 글꼴

[Pretendard](https://github.com/orioncactus/pretendard) (SIL Open Font License 1.1, [라이선스](bank/src/main/resources/static/css/fonts/LICENSE.txt))
