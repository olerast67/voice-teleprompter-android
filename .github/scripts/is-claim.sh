#!/usr/bin/env bash
# Exits 0 when an issue comment asks to work on the issue, in any common wording:
# "/take", "I'll take it", "Can I work on this?", "Please assign this to me", "I'd like to contribute to this",
# "беру", "Можно мне эту задачу?". Reads the comment from stdin. Tested by .github/scripts/test-is-claim.sh.
set -euo pipefail

# One line, lowercase. tr lowercases Latin only, so the Russian patterns list both cases.
text=$(tr '[:upper:]' '[:lower:]' | tr -s '[:space:]' ' ' | sed "s/^ //; s/ \$//; s/’/'/g")

# A long comment is a discussion or a report, not a claim.
[ ${#text} -le 600 ] || exit 1

# Check refusals before the positive patterns: "I can't work on this" also contains "work on this".
decline="\b(can't|cannot|won't|will not|(don't|do not) want to) (take|work on)\b|\b(don't|do not) assign\b|\bnot interested in\b"
# Questions about who works on it, and declines, are not claims.
if printf '%s' "$text" | grep -Eq "(who|anyone|somebody|someone)( is| will| can| wants)|is (anyone|someone|somebody) working|$decline|not able to|unassign|кто (возьм|делает|займ)|не (смогу|возьму|успею)|Не (смогу|возьму|успею)"; then
  exit 1
fi

claim="^/(take|assign)\b|\b(take|taking|grab) (it|this|that|on this|the issue|this issue|this one|this task)\b|\bassign(ed)? (it |this |this issue |the issue |this task )?(to )?me\b|\b(work|working) on (it|this|that|the issue|this issue|this one|this task|this feature|the fix)\b|\b(pick|picking) (it|this) up\b|\b(i'd|i would|i'll|i will|i want to|i'm|i am|let me)( like to| love to| happy to| try to| going to| interested in| be glad to)? (contribut|work|fix|implement|handle|tackle|translat|do)|\binterested in (working|contributing|fixing|translating|this)\b|\bi can (do|take|help|translate|fix|work|handle)|\bcan i (help|contribute|try|do|fix|translate|take|work)|\bmay i (help|contribute|try|do|fix|translate)|(беру|Беру|возьму|Возьму|займусь|Займусь|сделаю|Сделаю|переведу|Переведу|хочу (взять|сделать|помочь|перевести|заняться)|Хочу (взять|сделать|помочь|перевести|заняться)|можно (мне|я)|Можно (мне|я)|назначьте|Назначьте|назначь|Назначь)"

printf '%s' "$text" | grep -Eq "$claim"
