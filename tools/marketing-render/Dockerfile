FROM python:3.12-slim-bookworm
RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg fonts-dejavu-core libespeak-ng1 && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY renderer.py .
RUN useradd --system --uid 10001 --no-create-home worker
USER worker
ENV OMP_NUM_THREADS=2 OPENBLAS_NUM_THREADS=2 PYTHONUNBUFFERED=1
ENTRYPOINT ["python","/app/renderer.py"]
CMD ["--fila","/fila","--modelos","/modelos"]
