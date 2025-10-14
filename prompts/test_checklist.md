Before we begin, run this clojure code:

```
(require 'kaocha.repl)
```

We are going to improve test coverage for the HTTP route implementations in
hai.assistant.handlers.chat. The tests for these live in
./test/hai/assistant/chat_api_test.clj. Follow the same patterns as
hai.assistant.assistant-api-test.

We're going to go step by step, I will tell you a specific route, you then look
at the code to see all the parameters and logic that needs testing.
You then look at the tests to see what's already there. Then you add the missing
tests, following the established patterns.

After adding the test, run it, using your REPL. E.g.

```
(require 'hai.assistant.chat-api-test :reload)
(kaocha.repl/run #'hai.assistant.chat-api-test/basic-crud-test)
```

If it fails you may make ONE attempt to fix it, after that STOP and give control
back to me, and I will review, and tell you how to continue.

The first route that needs testing is:

Add a test that checks that access control / permissions work as expected, see
assistant-api-test for examples.

- A person (user1) makes a new knowledge base -> they now have admin access (implicitly)
- Another person (user2) is not allowed to create a new chat
- user2 is given read access
- Now user2 _can_ start a new chat
- But user2 can't update the model config
- When the original creator (user1) base lists the chats for that base, it sees the chat from user2

- **PATCH /chats/:chat-uuid**
  - When chat exists and user has update permissions, updates specified fields:
    - `name`: updates chat name
    - `history`: toggles history tracking
    - `archived`: sets/unsets archived-at timestamp
  - Returns updated chat on success
  - Requires `:permission.type/update` on chat entity

- **DELETE /chats/:chat-uuid**
  - When chat exists and user owns it, archives (soft deletes) the chat
  - Returns 204 No Content on success
  - When chat not found or user doesn't own it, returns 404 with `{"error": "Chat not found"}`

## Message Routes (nested under `/chats/:chat-uuid`)

- **GET /chats/:chat-uuid/messages**
  - When chat exists and is accessible, returns all messages for the chat
  - When chat not found or not accessible, returns 404 with `{"error": "Chat not found or not accessible"}`
  - Supports both user-owned chats and published chats (no user required)

- **POST /chats/:chat-uuid/messages**
  - When chat exists and is accessible, creates new message with:
    - `author`: "user" or "ai" 
    - `content`: message content string
  - For "user" author, associates with authenticated user
  - For "ai" author or anonymous access via "humble-assistant" client, uses anonymous user
  - Returns created message on success
  - When chat not accessible, returns 404 with `{"error": "Chat not found or not accessible"}`

- **GET /chats/:chat-uuid/messages/:message-uuid**
  - When message exists and chat is accessible, returns message with ID, chatId, user, userId, content, createdAt, updatedAt
  - When message not found or chat not accessible, returns 404 with `{"error": "Message not found or not accessible"}`

- **PATCH /chats/:chat-uuid/messages/:message-uuid**
  - When message exists and chat is accessible, updates message content
  - Returns updated message on success
  - When message not found, returns 404 with `{"error": "Message not found"}`
  - When chat not accessible, returns 404 with `{"error": "Message not found or not accessible"}`

## Additional Routes (not in main routing tree)

- **GET /chats/by-model-config/:ai-model-uuid** (via `GET-chats-by-mc`)
  - Returns all user's chats for a specific model config (base)
  - Sorted by creation date (most recent first)
