# The exercise animations. RepDB's license keeps the drawings out of our repository, so they are fetched here,
# always from the same commit, and only what `animate.py` makes of them goes on to the next stage.
FROM python:3.13-slim AS art
ARG REPDB=240f80216db18050f19d9cd8402ca126476d2b96
WORKDIR /art
RUN pip install --no-cache-dir numpy==2.5.5 pillow==13.0.0 scipy==1.18.1
ADD https://github.com/RepDB/exercise-dataset/archive/${REPDB}.tar.gz repdb.tar.gz
RUN mkdir repdb && tar xzf repdb.tar.gz -C repdb --strip-components=1 --wildcards '*/images/flat/*' && rm repdb.tar.gz
COPY art ./art
COPY catalog ./catalog
RUN python art/animate.py repdb sprites

FROM oven/bun:1.4-alpine AS site
WORKDIR /app
COPY package.json bun.lock ./
RUN bun install --frozen-lockfile
COPY catalog/exercises.json ./catalog/exercises.json
COPY web ./web
RUN bun run build

FROM oven/bun:1.4-alpine
WORKDIR /app
COPY package.json bun.lock ./
RUN bun install --frozen-lockfile --production
COPY catalog ./catalog
COPY food ./food
COPY src ./src
COPY bank ./bank
COPY --from=site /app/dist ./dist
COPY --from=art /art/sprites ./sprites
# Where profiles, plans, workouts, the phones to push to and the coach's recordings are kept. The volume mounted
# here takes this owner.
RUN chmod -R a+rX package.json src bank catalog food dist && mkdir data && chown bun data
USER bun
EXPOSE 8787
CMD ["bun", "src/index.ts"]
