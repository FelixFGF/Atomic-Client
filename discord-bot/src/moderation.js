// Text filter for tickets, ticket forms and forum posts. Mild insults pass. Slurs, threats and gibberish do not.
const BLOCKED = [/\bn[i1]gg(er|a|as)\b/i, /\bfagg?ots?\b/i, /\bretard(ed)?\b/i, /\bkys\b/i, /\bkill yourself\b/i];
const KEYBOARD = /qwert|asdf|zxcv|yxcv|hjkl|ghjk|fdsa|uiop/;
const VOWEL = /[aeiouy]/;

// Random letters: a letter run repeated, a keyboard row, a long consonant run, or most words without vowels.
function gibberish(text = '') {
  const words = text.toLowerCase().split(/\s+/).map((w) => w.replace(/[^a-z]/g, '')).filter(Boolean);
  const bad = words.filter((l) => l.length >= 4 && (/(.)\1{3,}/.test(l) || /[bcdfghjklmnpqrstvwxz]{6,}/.test(l)
    || (l.length >= 7 && !VOWEL.test(l)) || KEYBOARD.test(l)));
  if (bad.length) return true;
  const noVowel = words.filter((w) => !VOWEL.test(w)).length;
  return words.length >= 6 && noVowel / words.length > 0.7;
}

// Returns the message to show the user, or null when the text is fine.
function check(text = '') {
  if (BLOCKED.some((r) => r.test(text))) return 'This message contains a blocked word. Please rephrase it.';
  if (gibberish(text)) return 'Please write something meaningful. Random letters cannot be sent.';
  return null;
}

module.exports = { check, gibberish };
