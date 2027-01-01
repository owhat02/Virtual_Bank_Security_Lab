# 데이터베이스 설계

PostgreSQL 17. 테이블은 [마이그레이션 SQL](../bank/src/main/resources/db/migration)로만 바꾸며, Flyway가 서버 시작 때 순서대로 한 번씩 적용합니다.

## 관계도

```mermaid
erDiagram
    members ||--o{ accounts : "소유"
    accounts ||--o{ transactions : "입출금 기록"

    members {
        bigint id PK
        varchar login_id UK "로그인 아이디"
        varchar password_hash "BCrypt 해시"
        varchar name
        varchar role "CUSTOMER, COUNSELOR, ADMIN"
        timestamptz created_at
    }
    accounts {
        bigint id PK
        varchar account_number UK "9000-0000-0001 형식"
        bigint member_id FK
        bigint balance "원 단위, 0 이상"
        varchar alias "통장 이름"
        varchar pin_hash "계좌 비밀번호 BCrypt 해시"
        timestamptz closed_at "해지 시각, 정상이면 NULL"
        timestamptz created_at
    }
    transactions {
        bigint id PK
        bigint account_id FK
        varchar type "DEPOSIT, WITHDRAW, TRANSFER_IN, TRANSFER_OUT"
        bigint amount "0보다 큼"
        bigint balance_after "거래 직후 잔액"
        varchar counterparty "상대 계좌번호"
        varchar memo
        uuid transfer_id "이체 한 건을 묶는 값"
        timestamptz created_at
    }
```

## 이체가 저장되는 모습

계좌 1에서 계좌 2로 5만 원을 보내면 `transactions`에 2행이 생깁니다.

| account_id | type | amount | balance_after | counterparty | transfer_id |
|---|---|---|---|---|---|
| 1 | TRANSFER_OUT | 50000 | 950000 | 9000-0000-0002 | 같은 값 |
| 2 | TRANSFER_IN | 50000 | 1050000 | 9000-0000-0001 | 같은 값 |

입금과 출금은 각각 1행만 생기고 `counterparty`와 `transfer_id`가 비어 있습니다.

계좌의 `balance`는 항상 그 계좌의 입금 합계에서 출금 합계를 뺀 값과 같아야 합니다.

계좌를 해지해도 거래 기록이 남아야 하므로 행을 지우지 않고 `closed_at`만 채웁니다. 잔액이 0원이 아니면 해지할 수 없고, 이 규칙은 CHECK 제약으로도 지킵니다.

## 사용한 DB 기술

| 기술 | 쓰는 곳 |
|---|---|
| 트랜잭션 | 출금, 입금, 원장 2행을 모두 성공시키거나 모두 취소 |
| 행 잠금 (`SELECT ... FOR UPDATE`) | 동시에 이체해도 잔액보다 많이 나가지 않게 함 |
| 잠금 순서 고정 | 두 계좌를 항상 id 순으로 잠가 교착 상태 방지 |
| 제약 조건 (CHECK, UNIQUE, FK) | 음수 잔액, 돈이 남은 계좌의 해지, 중복 아이디, 주인 없는 계좌를 DB에서 한 번 더 차단 |
| 시퀀스 | 겹치지 않는 계좌번호 생성 |
| 인덱스 | 계좌별 거래내역 조회 |
| Flyway | 테이블 변경 이력 관리 |
| JPA, JdbcTemplate | 회원·계좌는 JPA, 원장 기록과 검색은 직접 쓴 SQL |

## 직접 확인하기

```bash
docker compose exec postgres psql -U minibank -d minibank
```

| 입력 | 내용 |
|---|---|
| `\dt` | 테이블 목록 |
| `\d accounts` | 테이블 구조 |
| `SELECT * FROM transactions ORDER BY id DESC LIMIT 10;` | 최근 거래 |
| `\q` | 나가기 |

DB 도구로 접속할 때는 호스트 `localhost`, 포트 `5433`, DB와 사용자 `minibank`, 비밀번호는 `.env`의 `POSTGRES_PASSWORD`를 사용합니다.

## 알려진 약점

- 거래내역 검색은 실습을 위해 SQL 인젝션에 취약하게 만들었습니다.
- 계좌 비밀번호는 경우의 수가 1만 개뿐입니다. 해시가 유출되면 대입으로 찾을 수 있습니다.
- 은행 서버가 DB 최고 권한 계정으로 접속합니다. 인젝션이 성공하면 피해가 커지므로, SQL 인젝션 보완 때 최소 권한 계정으로 바꿀 예정입니다.
