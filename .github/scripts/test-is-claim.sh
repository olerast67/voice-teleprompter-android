#!/usr/bin/env bash
# Checks is-claim.sh on comments people really wrote here and on comments that must not assign anyone.
set -uo pipefail
here=$(dirname "$0")
fail=0

claims=(
  "/take"
  "/take please"
  "/assign please"
  "I'll take it"
  "I’ll take it "
  "I'll take it"
  "Беру"
  "беру перевод"
  "Hi! I'd like to work on this feature and contribute to the project. I'm particularly interested in the text presentation and UI styling. Could you please consider assigning it to me?"
  "Hi! I'm interested in contributing to this feature. I'd love to help with the UI and styling. Would it be possible to get this issue assigned to me?"
  "Hi @olerast67! I’m a new contributor and would like to work on this issue. Could you please assign this issue to me? Thanks!"
  "Can I work on this?"
  "I can't reproduce the bug, but I can work on this."
  "I don't want to delay the fix. Can I work on this?"
  "Please assign this to me"
  "assign me"
  "I can do the Japanese translation"
  "I want to work on this"
  "Could I take this one?"
  "I would love to contribute to this issue"
  "Let me fix this"
  "Можно мне эту задачу?"
  "Хочу взять эту задачу"
  "Сделаю перевод на чешский"
  "/assign"
)
not_claims=(
  "Who is working on this?"
  "Is anyone working on this?"
  "Thanks for the fix!"
  "Samsung Galaxy S24 Ultra"
  "Sorry, I can't take this after all, please unassign me"
  "Please do not assign me"
  "Don't assign this issue to me"
  "I can't work on this"
  "I can’t work on this issue"
  "I cannot work on this task"
  "I won't take this one"
  "I will not work on this"
  "I don't want to work on this"
  "I don't want to take this"
  "I do not want to work on this"
  "I do not want to take this"
  "I am not interested in this"
  "/takeout"
  "/assignment"
  "The crash happens on startup, here is the log"
  "Кто возьмёт эту задачу?"
  "Не смогу доделать, извините"
)

for c in "${claims[@]}"; do
  printf '%s' "$c" | bash "$here/is-claim.sh" || { echo "missed a claim: $c"; fail=1; }
done
for c in "${not_claims[@]}"; do
  if printf '%s' "$c" | bash "$here/is-claim.sh"; then echo "took as a claim: $c"; fail=1; fi
done
long=$(printf 'word %.0s' $(seq 1 200))
if printf 'I will take it. %s' "$long" | bash "$here/is-claim.sh"; then echo "took a long comment as a claim"; fail=1; fi

[ "$fail" = 0 ] && echo "is-claim: all ${#claims[@]} claims and $(( ${#not_claims[@]} + 1 )) other comments sorted right"
exit "$fail"
