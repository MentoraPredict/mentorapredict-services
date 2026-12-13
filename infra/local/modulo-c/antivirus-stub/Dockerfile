# Local antivirus stub for Module C. It only answers a fixed verdict: never use it outside local
# development or as a real malware scanner.
FROM python:3.12-alpine

ENV PYTHONDONTWRITEBYTECODE=1
WORKDIR /app
COPY server.py /app/server.py

USER 10001:10001
EXPOSE 8080
CMD ["python", "/app/server.py"]
