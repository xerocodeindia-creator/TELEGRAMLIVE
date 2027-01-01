# Aarohi + Aisha dashboards for the Hostinger VPS (6 Dec 2026). No secrets here: every value comes from the container env at run time.
FROM node:20-alpine AS deps
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund

FROM node:20-alpine AS build
WORKDIR /app
ENV NEXT_TELEMETRY_DISABLED=1
# Bot name is baked in at build time (NEXT_PUBLIC_*). Empty = Aarohi (default image :latest); "Aisha" for :aisha-latest.
ARG NEXT_PUBLIC_BOT_NAME=
ENV NEXT_PUBLIC_BOT_NAME=$NEXT_PUBLIC_BOT_NAME
COPY --from=deps /app/node_modules ./node_modules
COPY . .
RUN npm run build

FROM node:20-alpine
WORKDIR /app
ENV NODE_ENV=production NEXT_TELEMETRY_DISABLED=1 PORT=3000 HOSTNAME=0.0.0.0
# v8.9 (1 Jan 2027): reads trade screenshots on the server itself (src/lib/done-check.ts).
RUN apk add --no-cache tesseract-ocr tesseract-ocr-data-eng imagemagick imagemagick-jpeg && convert -size 300x200 xc:white jpg:/tmp/a.jpg && convert - -colorspace Gray -resize 200% -depth 8 png:- < /tmp/a.jpg | tesseract - - -l eng --psm 11 > /dev/null && rm /tmp/a.jpg
RUN addgroup -S app && adduser -S app -G app
COPY --from=build --chown=app:app /app/.next/standalone ./
COPY --from=build --chown=app:app /app/.next/static ./.next/static
COPY --from=build --chown=app:app /app/public ./public
USER app
EXPOSE 3000
HEALTHCHECK --interval=30s --timeout=5s --start-period=20s CMD wget -qO- http://127.0.0.1:3000/api/auth >/dev/null 2>&1 || exit 1
CMD ["node", "server.js"]
