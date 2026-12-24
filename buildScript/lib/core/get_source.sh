#!/bin/bash
set -e

# Fetching pinned sources needs no NDK; keep this script runnable in
# lightweight CI jobs (config-check CLI build, Go tests) without env.sh.
ENV_NB4A=1
source "buildScript/lib/core/get_source_env.sh"
REPO_ROOT="$(pwd)"
SING_BOX_PATCH="$REPO_ROOT/buildScript/lib/core/sing-box-1.14.10-neko.patch"
SING_QUIC_PATCH="$REPO_ROOT/buildScript/lib/core/sing-quic-0.7.2-neko.patch"
MOBILE_PATCH="$REPO_ROOT/buildScript/lib/core/mobile-seq-permanent-pin.patch"
pushd ..

####

SING_BOX_REPO="https://github.com/SagerNet/sing-box.git"
if [ ! -d "sing-box" ]; then
  git clone --no-checkout "$SING_BOX_REPO"
fi
pushd sing-box
if ! git cat-file -e "${COMMIT_SING_BOX}^{commit}" 2>/dev/null; then
  git fetch --tags --force "$SING_BOX_REPO"
fi
git checkout -f --detach "$COMMIT_SING_BOX"
git clean -fd
git apply --whitespace=nowarn "$SING_BOX_PATCH"
popd

####

SING_QUIC_REPO="https://github.com/SagerNet/sing-quic.git"
if [ ! -d "sing-quic" ]; then
  git clone --no-checkout "$SING_QUIC_REPO"
fi
pushd sing-quic
if ! git cat-file -e "${COMMIT_SING_QUIC}^{commit}" 2>/dev/null; then
  git fetch --tags --force "$SING_QUIC_REPO"
fi
git checkout -f --detach "$COMMIT_SING_QUIC"
git clean -fd
git apply --whitespace=nowarn "$SING_QUIC_PATCH"
popd

####

if [ ! -d "libneko" ]; then
  git clone --no-checkout https://github.com/MatsuriDayo/libneko.git
fi
pushd libneko
git checkout "$COMMIT_LIBNEKO"
popd

####

# golang.org/x/mobile is replaced by this sibling (libcore/go.mod) so
# the Seq.java copied into the AAR by gobind carries the permanent
# pin for process-lifetime interfaces. Pinned to the commit the
# go.mod pseudo-version named; bump deliberately with the patch.
if [ ! -d "mobile" ]; then
  git clone --no-checkout https://github.com/golang/mobile.git
fi
pushd mobile
if ! git cat-file -e "${COMMIT_MOBILE}^{commit}" 2>/dev/null; then
  git fetch --tags --force https://github.com/golang/mobile.git
fi
git checkout -f --detach "$COMMIT_MOBILE"
git clean -fd
git apply --whitespace=nowarn "$MOBILE_PATCH"
popd

####

popd
