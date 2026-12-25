FROM oven/bun:1.4-alpine
WORKDIR /app
COPY package.json bun.lock ./
RUN bun install --frozen-lockfile --production
COPY src ./src
COPY bank ./bank
# Where the phones to push to and the coach's recordings are kept. The volume mounted here takes this owner.
RUN mkdir data && chown bun data
USER bun
EXPOSE 8787
CMD ["bun", "src/index.ts"]
