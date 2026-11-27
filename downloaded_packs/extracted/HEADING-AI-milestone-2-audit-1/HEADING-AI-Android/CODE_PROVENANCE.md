# Code Provenance and Third-Party Compliance

HEADING's existing source and license notices must be preserved. The AURA repository is used as a reference for public feature behaviour and architecture only in this clean-room implementation plan; no AURA source files are copied into HEADING by this change.

Before implementation or distribution:

- Review HEADING's root TAMCL v1.0 license and mandatory attribution/content conditions.
- Review every third-party dependency and asset license; maintain a `THIRD_PARTY_NOTICES.md` file.
- AURA's Android project is licensed AGPL-3.0 with a separate exception document for specified Google libraries. The exception does not automatically apply to other code or assets.
- AURA's `aura-mcp-connect` component has its own MIT license; treat it as a separate component with its own notice obligations.
- Do not remove, rewrite or conceal upstream copyright/license notices.
- If any upstream code is ever intentionally reused, stop clean-room implementation for that component and obtain a license compatibility review before proceeding.

This file records the current plan, not legal advice or a final legal opinion.
