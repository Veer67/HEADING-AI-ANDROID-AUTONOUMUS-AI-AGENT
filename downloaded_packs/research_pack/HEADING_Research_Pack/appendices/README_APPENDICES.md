# Appendices — Evaluation and Workflow Catalogs

These files contain **candidate test plans and workflow patterns** for HEADING. They are not evidence that features exist or tests have passed.

- `CAPABILITY_CATALOG.jsonl`: canonical capabilities, execution target, offline mode, prerequisites and unsupported behaviour.
- `HEADING_TASK_WORKFLOWS.jsonl`: useful task workflows across files, apps, browser, screen, MCP, devices, RAG and scheduling.
- `HEADING_EVALUATION_CASES.jsonl`: acceptance/evaluation cases with target OS and network mode variations.
- `SCENARIO_VARIATION_CATALOG.jsonl`: larger model/platform/runtime/fault combinations to expand into repeatable tests.
- `REFERENCE_DATA_CONTRACTS.md`: suggested device, task, tool, approval and event envelopes.
- `TEST_EXECUTION_TEMPLATE.md`: safe test-run record template.

Use these in batches. Prioritize read-only and reversible tests before exposing write operations. Never execute destructive test scenarios against real personal data; use disposable directories, fake websites, test accounts and isolated virtual machines.
