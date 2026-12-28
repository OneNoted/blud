#!/bin/sh
set -eu

version=$(blood --version | cut -d' ' -f2)
grep -q "refs/tags/v$version\"" package.lock || blood pkg update
blood pkg fetch
