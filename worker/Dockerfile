FROM python:3.11-slim-bookworm
WORKDIR /app
RUN pip install --no-cache-dir pika==1.3.2
COPY *.py .
USER 10001
RUN python -m unittest
CMD ["python","-u","worker.py"]
