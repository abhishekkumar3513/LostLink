FROM python:3.11-slim-bookworm AS base
WORKDIR /app
ENV PYTHONDONTWRITEBYTECODE=1 HOME=/tmp MODEL_DIR=/models OMP_NUM_THREADS=2 MKL_NUM_THREADS=2 HF_HUB_OFFLINE=1
RUN mkdir /models && chown 10001:10001 /models
RUN pip install --no-cache-dir --retries 5 --timeout 120 --index-url https://download.pytorch.org/whl/cpu --no-deps torch==2.10.0+cpu torchvision==0.25.0+cpu
COPY requirements.txt .
RUN pip install --no-cache-dir --timeout 120 -r requirements.txt && pip check
COPY main.py encoders.py cache_models.py .

FROM base AS test
RUN pip install --no-cache-dir pytest==9.0.2 httpx==0.28.1
COPY test_*.py .
RUN python -m pytest -q && touch /passed

FROM base
COPY --from=test /passed /passed
RUN useradd --uid 10001 --no-create-home --home-dir /tmp --shell /usr/sbin/nologin inference
USER 10001
CMD ["uvicorn", "main:app", "--host", "0.0.0.0", "--port", "8000"]
