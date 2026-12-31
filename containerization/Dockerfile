FROM python:3.12-slim

WORKDIR /app

ENV PYTHONUNBUFFERED=1 \
    PYTHONDONTWRITEBYTECODE=1 \
    DATA_DIR=/data

# 本项目只使用 Python 标准库，无需安装第三方依赖。
COPY requirements.txt ./
COPY app/ ./app/

RUN useradd --create-home appuser \
    && mkdir -p /data \
    && chown appuser:appuser /data

USER appuser

VOLUME ["/data"]
EXPOSE 8080

CMD ["python", "-m", "app.main"]
