# H Drive 3.17.10 Plan — Forum topic 408 fix

Root cause (code read): validateUploadDrive force-verified live topics on every upload; GetForumTopics timeout (408) failed upload even though topic IDs were persisted.

- [ ] Cache: complete persisted/memory topic IDs trusted; skip live verify within TTL
- [ ] Retry: GetChat/GetSupergroup/GetForumTopics transient errors (408/429/5xx) retry with backoff
- [ ] Fallback: live verify transient failure + complete cache = upload continues with cached IDs
- [ ] No cache + failure = guided English error (no channel/General fallback)
- [ ] Version 3.17.10 / code 32, build test, publish GitHub, verify size/link
