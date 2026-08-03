#!/bin/sh
set -e

until aws dynamodb list-tables --endpoint-url http://dynamodb:8000 >/dev/null 2>&1; do
  sleep 2
done

if ! aws dynamodb describe-table --table-name refresh_tokens --endpoint-url http://dynamodb:8000 >/dev/null 2>&1; then
  aws dynamodb create-table \
    --table-name refresh_tokens \
    --attribute-definitions AttributeName=refreshToken,AttributeType=S \
    --key-schema AttributeName=refreshToken,KeyType=HASH \
    --billing-mode PAY_PER_REQUEST \
    --endpoint-url http://dynamodb:8000
  aws dynamodb wait table-exists --table-name refresh_tokens --endpoint-url http://dynamodb:8000
fi

aws dynamodb update-time-to-live \
  --table-name refresh_tokens \
  --time-to-live-specification "Enabled=true,AttributeName=expiresAt" \
  --endpoint-url http://dynamodb:8000 >/dev/null 2>&1 || true
