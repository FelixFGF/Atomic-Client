# Atomic Client Discord bot

Sets up and runs the English Atomic Client Discord server.

- `/setup` creates roles, channels, rules with an accept button, an ideas forum and the ticket panel.
- Tickets for crashes, bugs, support and reports, with a private channel per ticket.
- Posts new Modrinth versions in the updates channel.
- Automod with strikes, timeouts and appeals by DM.
- Level cards, creator programme and cosmetic submissions.

## Run it

1. Install Node.js 20 or newer, then `npm install`.
2. Copy `.env.example` to `.env` and put your bot token in it. Never commit or share `.env`.
3. `npm start`, then run `/setup` once on your server.
