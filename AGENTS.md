# Agent Instructions

Do not write plans if not explicitly asked.

## Business code
- Basic physic is enough
- The universe is considered to have only 2 dimensions
- The model must be completely separated from the interface
- Perform coordinate mapping only for the interface

## Architecture
- Model and physics: Java, without Android related code
- UI layer: Kotlin + Jetpack Compose
- Favor Java over Kotlin
- Always only the latest best practices
- Use latest stable versions of dependencies
- No need to support old Android versions
- Prioritize code simplicity over defensive programming because this software is for learning, not for production use

## Code Style
- Indent with tabs
- No space after `//` in comments
- Double quotes for strings
- For if/else conditions, move else to a new line
- Avoid abbreviating variable names (exceptions are made for common domain terms and short-lived loop counters)
- Do not use comment to track changes (like "before it was done like this, and now we do it like that")

## Documentation
- Update README file when features are updated
- Mentions only features and architecture choices in the documentation
- Do not mention technical details
