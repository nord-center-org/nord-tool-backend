FROM python:3.12-slim-bookworm
RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg fonts-dejavu-core libespeak-ng1 chromium nodejs npm && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
RUN npm install --no-save --omit=dev playwright-core@1.65.2 && npm cache clean --force
COPY renderer.py capture-caixinha.cjs modelo-demo.xlsx .
RUN useradd --system --uid 10001 --no-create-home worker
USER worker
ENV NORD_CHROMIUM_EXECUTABLE=/usr/bin/chromium OMP_NUM_THREADS=2 OPENBLAS_NUM_THREADS=2 PYTHONUNBUFFERED=1
ENTRYPOINT ["python","/app/renderer.py"]
CMD ["--fila","/fila","--modelos","/modelos"]
