# Built only from a reviewed default-branch archive; never an untrusted PR.
FROM debian:bookworm-slim@sha256:7ff6ba31527b9e336162fa061746c366c4b2032f4d2cff2078bea43f78efe3f8 AS tools
# Freeze package resolution; no account files or host tool/cache directories enter context.
RUN printf 'deb [check-valid-until=no] http://snapshot.debian.org/archive/debian/20261020T000000Z bookworm main\ndeb [check-valid-until=no] http://snapshot.debian.org/archive/debian-security/20261020T000000Z bookworm-security main\n' > /etc/apt/sources.list \
 && rm -f /etc/apt/sources.list.d/* \
 && apt-get update && apt-get install -y --no-install-recommends ca-certificates curl git make g++ unzip xz-utils docker.io rsync \
 && rm -rf /var/lib/apt/lists/*
RUN curl -fsSL https://github.com/jdx/mise/releases/download/v2026.10.12/mise-v2026.10.12-linux-x64 -o /usr/local/bin/mise \
 && echo '72404716768b5b044cbd5170136d3d795cbd592658b6e932b66f0f8d67a54875  /usr/local/bin/mise' | sha256sum -c - \
 && chmod 755 /usr/local/bin/mise \
 && mkdir -p /usr/local/lib/docker/cli-plugins \
 && curl -fsSL https://github.com/docker/compose/releases/download/v2.39.4/docker-compose-linux-x86_64 -o /usr/local/lib/docker/cli-plugins/docker-compose \
 && echo '7af95166a730b87e172d4fc9aefea8725d3c6c7327d59149267b452114ddb7d4  /usr/local/lib/docker/cli-plugins/docker-compose' | sha256sum -c - \
 && chmod 755 /usr/local/lib/docker/cli-plugins/docker-compose
ENV MISE_DATA_DIR=/opt/mise MISE_CONFIG_DIR=/opt/mise-config MISE_CACHE_DIR=/tmp/mise-cache
COPY mise.toml /policy/mise.toml
WORKDIR /policy
RUN mise trust /policy/mise.toml && mise install && mise reshim && chmod -R a+rX /opt/mise
ENV PATH=/opt/mise/installs/java/temurin-21.0.12+101.0.LTS/bin:/opt/mise/installs/node/22.23.3/bin:/opt/mise/installs/python/3.12.15/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
FROM tools AS warm
# Only clean Git-tracked reviewed source is copied. No .git, ignored files, tokens or host caches.
COPY . /work
WORKDIR /work
ENV HOME=/warm GRADLE_USER_HOME=/warm/.gradle CI=true MISE_TRUSTED_CONFIG_PATHS=/work
RUN mkdir -p /warm /opt/wheels \
 && python -m pip download --only-binary=:all: -r scripts/dev/requirements.txt -d /opt/wheels \
 && python scripts/pr-agent/image/warm.py \
 && mkdir -p /opt/nh-cache/.gradle \
 && cp -R /warm/.npm /opt/nh-cache/.npm \
 && cp -R /warm/.gradle/caches /warm/.gradle/wrapper /opt/nh-cache/.gradle/ \
 && find /opt/nh-cache -type f -name '*.lock' -delete \
 && chmod -R a+rX /opt/nh-cache /opt/wheels
FROM tools
COPY --from=warm /opt/nh-cache /opt/nh-cache
COPY --from=warm /opt/wheels /opt/wheels
# Arbitrary runner UID executes with read-only root and bounded tmpfs work/home.
WORKDIR /work
