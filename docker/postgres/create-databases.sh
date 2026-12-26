#!/usr/bin/env bash
# PostgreSQL chỉ chạy script này ở lần khởi động đầu tiên, khi volume còn trống.
set -euo pipefail

create_database() {
    local name="$1" password="$2"
    psql -v ON_ERROR_STOP=1 -U postgres -v name="$name" -v password="$password" <<'SQL'
CREATE USER :"name" PASSWORD :'password';
CREATE DATABASE :"name" OWNER :"name";
REVOKE CONNECT ON DATABASE :"name" FROM PUBLIC;
SQL
}

create_database user_db "$USER_DB_PASSWORD"
create_database wallet_db "$WALLET_DB_PASSWORD"
create_database transaction_db "$TRANSACTION_DB_PASSWORD"
create_database payment_db "$PAYMENT_DB_PASSWORD"
create_database notification_db "$NOTIFICATION_DB_PASSWORD"
