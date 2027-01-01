#!/bin/sh
set -eu
cd "$(git rev-parse --show-toplevel)"
pattern='(^|[^[:alnum:]_])((with_)?(hover|pressed)_(bg|color|border|opacity|transition|scale)|(with_)?inherit_hover)([^[:alnum:]_]|$)|transition[[:space:]]*:.*(RESPONSE|CHOICE|PANE_FADE)|\.(Curve|Spring)\((RESPONSE|PANE_FADE)\.'
if git grep --untracked -nE "$pattern" -- 'front/*.blood' 'phone/*.blood' 'next/*.blood' ':!front/feel.blood'
then
    echo 'Keep pointer styles and their transitions in front/feel.blood.' >&2
    exit 1
else
    code=$?
    if [ "$code" -ne 1 ]; then exit "$code"; fi
fi
