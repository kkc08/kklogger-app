FROM python:3.12-alpine

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1

RUN addgroup -S auth && adduser -S -G auth auth
WORKDIR /app
COPY --chown=auth:auth auth_validator.py /app/auth_validator.py
USER auth
EXPOSE 8081
CMD ["python", "/app/auth_validator.py"]
