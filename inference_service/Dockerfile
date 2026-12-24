# build context = repository root (app.py loads ../models)
FROM python:3.12-slim
ENV PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1
WORKDIR /srv
COPY inference_service/requirements.txt inference_service/requirements.txt
RUN pip install --no-cache-dir --only-binary :all: -r inference_service/requirements.txt
COPY inference_service/*.py inference_service/
COPY models/ models/
RUN useradd --no-create-home app
USER app
WORKDIR /srv/inference_service
EXPOSE 8000
CMD ["python", "-m", "uvicorn", "app:app", "--host", "0.0.0.0", "--port", "8000"]
