# zAhMigrator

Migrate `items.json` zAuctionHouse storage file between Minecraft versions.

### Usage
1. Start your server on **old** version of Minecraft e.g. 1.21.4.
2. Run `/zahm prepare`.
3. Stop your server.
4. **DELETE zAuctionHouse plugin from `plugins` folder.**
5. Upgrade your server to target version e.g. 1.21.8.
6. Start your server.
7. Run `/zahm load`.
8. Stop your server.
9. Add back zAuctionHouse plugin.

Migration is complete, all items should load as expected.
