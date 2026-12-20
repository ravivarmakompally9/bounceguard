"""The Money Brain's function list (build spec 7.4). Short descriptions keep the prompt small on the phone."""

def fn(name, desc, props=None, required=None):
    return {"type": "function", "function": {"name": name, "description": desc, "parameters": {
        "type": "object", "properties": props or {}, "required": required or []}}}

S = lambda d, enum=None: {"type": "string", "description": d, **({"enum": enum} if enum else {})}
N = lambda d: {"type": "number", "description": d}
B = lambda d: {"type": "boolean", "description": d}

WHEN = ["today", "tomorrow", "this_week", "after_salary", "next_month"]
CATS = ["food", "transport", "groceries", "shopping", "health", "bills", "other"]
METERS = ["emi_income", "rent_income", "savings_rate", "buffer", "bills_on_time", "insurance", "investing"]
TONES = ["gentle", "strict", "funny"]

TOOLS = [
    fn("set_profile", "Save the user's answers about themselves", {
        "age": N("Age in years"), "city": S("City"), "job": S("Work type", ["salaried", "self_employed", "gig", "student", "homemaker"]),
        "dependants": N("People who depend on the user"), "health_ins": B("Has health insurance"), "term_ins": B("Has term life insurance"),
        "invests_monthly": B("Invests every month"), "tone": S("Coach tone", TONES), "language": S("App language", ["te", "hi", "en"])}),
    fn("add_goal", "Create a savings goal", {"name": S("Goal name"), "target_amount": N("Rupees"), "by_date": S("Month as jan..dec")}, ["name"]),
    fn("health_status", "Show money health score or one meter", {"meter": S("Meter", METERS)}),
    fn("explain", "Explain why something is so: a bill, meter, merchant or number on screen", {"item": S("What to explain")}, ["item"]),
    fn("check_bill", "Is there enough money for a bill", {"bill": S("Bill name, all_emis or all")}, ["bill"]),
    fn("list_bills", "List upcoming bills", {"period": S("Period", ["week", "month"]), "type": S("Type", ["emi", "subscription", "card", "all"])}),
    fn("bounce_status", "What happened with a bounced payment and what to do", {"bill": S("Bill name")}),
    fn("free_to_spend", "How much the user can spend until salary"),
    fn("check_spend", "Can the user afford to spend an amount", {"amount": N("Rupees"), "when": S("When", WHEN),
        "from_account": S("Bank account name")}, ["amount"]),
    fn("what_if", "Simulate an event on the forecast", {"event": S("Event", ["salary_late", "big_expense"]), "days": N("Days late"),
        "amount": N("Rupees")}, ["event"]),
    fn("log_cash", "Record a cash spend", {"amount": N("Rupees"), "category": S("Category", CATS), "note": S("Short note")}, ["amount", "category"]),
    fn("salary_plan", "Show, change or lock the salary-day plan", {"action": S("Action", ["show", "change", "lock"]),
        "pot": S("Pot", ["bills", "savings", "goals", "spending", "buffer"]), "amount": N("Rupees")}, ["action"]),
    fn("add_reminder", "Set a reminder", {"trigger": S("When", ["salary_day", "before_bill", "weekly", "tomorrow"]), "text": S("Reminder text"),
        "amount": N("Rupees")}, ["trigger", "text"]),
    fn("goal_status", "Progress on a savings goal", {"goal": S("Goal name")}),
    fn("record_transaction", "Turn a bank SMS into a transaction", {"account": S("Last digits like x1234"), "type": S("Type", ["debit", "credit"]),
        "amount": N("Rupees"), "merchant": S("Merchant or payer as written"), "balance": N("Available balance"), "date": S("YYYY-MM-DD")},
        ["account", "type", "amount"]),
    fn("coach", "Pick a coaching message", {"kind": S("Kind", ["overspend_food", "overspend_shopping", "saved_well", "goal_behind", "goal_on_track", "salary_day"]),
        "tone": S("Tone", TONES), "goal": S("Goal name")}, ["kind"]),
    fn("clarify", "Ask the user to pick when the request is unclear", {"options": {"type": "array", "description": "Up to 3 function names",
        "items": {"type": "string"}}}, ["options"]),
]
NAMES = [t["function"]["name"] for t in TOOLS]
SYSTEM = "You are a model that can do function calling with the following functions"

def _compact():
    """Short action list (about 200 tokens) used by our fine-tuned model, so the phone reads less before answering."""
    lines = []
    for t in TOOLS:
        f = t["function"]; req = set(f["parameters"]["required"]); args = []
        for k, v in f["parameters"]["properties"].items():
            a = k + ("" if k in req else "?")
            if "enum" in v: a += "=" + "|".join(v["enum"])
            args.append(a)
        lines.append(f"{f['name']}({', '.join(args)})")
    return "Pick one function for the user's money request and fill its values. Amounts are in rupees.\n" + "\n".join(lines)

COMPACT_SYSTEM = _compact()

def compact_messages(query):
    return [{"role": "developer", "content": COMPACT_SYSTEM}, {"role": "user", "content": query}]
