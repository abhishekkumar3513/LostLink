"""One message in flight. Never acknowledge work before confirming its result."""
import json
import os
import time
import uuid
import urllib.request
import urllib.error
from datetime import datetime, timezone
from pathlib import Path

import pika

READY = Path("/tmp/ready")
EXCHANGE = "lostlink.jobs"


def validate(body):
    event = json.loads(body)
    if (not isinstance(event, dict) or event.get("eventType") != "embedding.requested"
            or event.get("schemaVersion") != 1 or event.get("payload") != {}
            or type(event.get("reportVersion")) is not int or event["reportVersion"] < 0
            or type(event.get("attempt")) is not int or not 1 <= event["attempt"] <= 4):
        raise ValueError()
    for key in ("eventId", "reportId", "correlationId"):
        if str(uuid.UUID(str(event[key]))) != event[key]:
            raise ValueError()
    if datetime.fromisoformat(event["createdAt"]).tzinfo is None:
        raise ValueError()
    return event


def compute(event):
    url = "http://backend:8080/internal/jobs/" + event["eventId"]
    request = urllib.request.Request(url, headers={"X-Worker-Key": os.environ["WORKER_SECRET"]})
    try:
        with urllib.request.urlopen(request, timeout=20) as response:
            features = response.read()
    except urllib.error.HTTPError as error:
        if error.code == 404:
            return None  # cancelled, superseded or already handled
        return {"failure": "STORAGE"}
    except OSError:
        return {"failure": "INPUT"}
    request = urllib.request.Request("http://ml:8000/internal/embed", data=features,
                                     headers={"X-ML-Key": os.environ["ML_SECRET"],
                                              "Content-Type": "application/json"})
    try:
        started = time.monotonic()
        with urllib.request.urlopen(request, timeout=25) as response:
            return {"vectors": json.load(response), "inferenceMillis": round((time.monotonic() - started) * 1000)}
    except (OSError, ValueError):
        return {"failure": "INFERENCE"}


def deliver(channel, method, properties, body):
    READY.touch()
    tag = method.delivery_tag
    try:
        event = validate(body)
    except (KeyError, TypeError, ValueError, RecursionError):
        channel.basic_reject(tag, requeue=False)
        return
    payload = compute(event)
    if payload is not None:
        result = {key: event[key] for key in ("correlationId", "reportId", "reportVersion", "attempt")}
        result.update(eventId=str(uuid.uuid4()), requestId=event["eventId"],
                      createdAt=datetime.now(timezone.utc).isoformat(),
                      eventType="embedding.result", schemaVersion=1, payload=payload)
        channel.basic_publish(EXCHANGE, "result", json.dumps(result).encode(),
                              pika.BasicProperties(delivery_mode=2, content_type="application/json",
                                                   message_id=result["eventId"],
                                                   correlation_id=result["correlationId"]), mandatory=True)
    channel.basic_ack(tag)
    READY.touch()


def run():
    while True:
        connection = None
        try:
            credentials = pika.PlainCredentials("lostlink", os.environ["RABBIT_PASSWORD"])
            connection = pika.BlockingConnection(pika.ConnectionParameters(
                host="rabbit", credentials=credentials, heartbeat=120, blocked_connection_timeout=30))
            channel = connection.channel()
            channel.queue_declare("item.processing.queue", passive=True)
            channel.basic_qos(prefetch_count=1)
            channel.confirm_delivery()
            channel.basic_consume("item.processing.queue", deliver, auto_ack=False)
            print("Worker connected")
            while connection.is_open and channel.is_open:
                READY.touch()
                connection.process_data_events(time_limit=5)
        except Exception as failure:
            print("Reconnecting:", type(failure).__name__)
        finally:
            READY.unlink(missing_ok=True)
            if connection and connection.is_open:
                try:
                    connection.close()
                except pika.exceptions.AMQPError:
                    pass
        time.sleep(3)


if __name__ == "__main__":
    run()
