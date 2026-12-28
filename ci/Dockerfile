# SPDX-License-Identifier: GPL-3.0-or-later
# Job image for the Gitea runner (SETUP.md §7). Build: docker build -t stoerspiel-ci:21 ci/
FROM eclipse-temurin:21-jdk
ARG CMDLINE_TOOLS=commandlinetools-linux_latest.zip
ENV ANDROID_HOME=/opt/android-sdk
ENV PATH=$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH
# libgl1, libx11-6 and libfontconfig1 are needed by Skiko for the Compose desktop tests.
RUN apt-get update && apt-get install -y --no-install-recommends curl unzip git nodejs \
    libgl1 libx11-6 libfontconfig1 \
 && rm -rf /var/lib/apt/lists/*
RUN mkdir -p $ANDROID_HOME/cmdline-tools \
 && curl -fsSL https://dl.google.com/android/repository/$CMDLINE_TOOLS -o /tmp/tools.zip \
 && unzip -q /tmp/tools.zip -d $ANDROID_HOME/cmdline-tools \
 && mv $ANDROID_HOME/cmdline-tools/cmdline-tools $ANDROID_HOME/cmdline-tools/latest \
 && rm /tmp/tools.zip \
 && yes | sdkmanager --licenses >/dev/null \
 && sdkmanager "platform-tools" "platforms;android-37.1" "build-tools;36.0.0"
