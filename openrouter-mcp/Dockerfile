FROM oven/bun:1.4-alpine
WORKDIR /app
COPY package.json bun.lock ./
RUN bun install --frozen-lockfile --production
COPY src ./src
# Where the tasks, their files and who is signed in are kept. The volume mounted here takes this owner.
RUN chmod -R a+rX package.json src && mkdir data && chown bun data
USER bun
EXPOSE 8787
CMD ["bun", "src/index.ts"]
