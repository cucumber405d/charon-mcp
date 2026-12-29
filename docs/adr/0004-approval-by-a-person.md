# 4. The server asks a person before risky calls

**Situation.** A model can be wrong, and a file or mail it reads can contain instructions of a stranger. Many clients ask before
a tool call, but not all, and the server cannot see whether they did.

**Decision.** Each tool declares its risk. By default `DESTRUCTIVE` tools run only after the person at the client has agreed to exactly
this call, through *elicitation*. The operator can change which risk levels are concerned, except for tools that always demand
approval (`mail.send`).

**Consequences.**
- Clients without elicitation cannot use these tools.
- The answer comes from the client. This protects against mistakes of the model, not against a dishonest client; scopes, roles
  and lists of allowed recipients limit that.
- Checks inside a tool run after the approval, so a person can approve a call that is then refused.
