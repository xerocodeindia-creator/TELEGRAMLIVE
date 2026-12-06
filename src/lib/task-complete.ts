// Marks a client's task complete (same state change + messages as the n8n workflow).
// Used by the "Task complete" button and by the "Task submit" (screenshot proof) form.
import { n8nConfig, findByColumn, upsertByClientId, sendTelegram, logAdminMessage, pauseAfterHumanReply, type Row } from "@/lib/n8n";
import { IS_AISHA } from "@/lib/brand";
import { TASK3_ON_HOLD, TASK_IDS, completionPlan, isV3, isV4, type TaskId } from "@/lib/task-messages";

export async function findClient(clientId: string): Promise<Row | undefined> {
  return findByColumn(n8nConfig().tables.clients, "client_id", clientId);
}

export function completedOf(row?: Row): string[] {
  try { const v = JSON.parse(String(row?.completed_tasks || "[]")); if (Array.isArray(v)) return v.map(String); } catch {}
  return [];
}

function listOf(value: unknown): string[] {
  try { const v = JSON.parse(String(value || "[]")); if (Array.isArray(v)) return v.map(String); } catch {}
  return [];
}

export class StepError extends Error { constructor(message: string, public detail = "") { super(message); } }

export async function completeTask(clientId: string, taskId: TaskId, sendMessages: boolean, row?: Row) {
  if (TASK3_ON_HOLD && taskId === "task_3") throw new StepError("Task 3 abhi band hai, isliye complete nahi ho sakta.");
  const cfg = n8nConfig();
  if (!row) {
    try { row = await findClient(clientId); }
    catch (error) { throw new StepError("Could not read client progress.", error instanceof Error ? error.message : ""); }
  }
  const completed = completedOf(row);
  const index = TASK_IDS.indexOf(taskId);
  // Completing a later task also records the earlier ones, so the order stays consistent.
  // Aisha's two tasks can be done in either order, so only this task is recorded.
  // Aarohi v3 users (28 Nov 2026): the Task 3 slot is HDFC SKY, recorded as "task_3_hdfc" like the workflow does.
  const v3 = isV3(String(row?.task_order || ""));
  // Aarohi v4 users (6 Dec 2026): 5paisa Alpha (Task 2 slot) is recorded as "task_2_5paisa", HDFC SKY as "task_3_hdfc";
  // the order is not fixed by slot, so only this task is recorded.
  const v4 = isV4(String(row?.task_order || ""));
  for (const t of (IS_AISHA || v4) ? [taskId] : TASK_IDS.slice(0, index + 1)) {
    const id = (v3 || v4) && t === "task_3" ? "task_3_hdfc" : v4 && t === "task_2_choice_finx" ? "task_2_5paisa" : t;
    if (!completed.includes(id)) completed.push(id);
  }

  const plan = completionPlan(taskId, completed, listOf(row?.skipped_tasks), String(row?.task_order || ""));
  try {
    await upsertByClientId(cfg.tables.clients, clientId, {
      completed_tasks: JSON.stringify(completed),
      current_task: plan.next.current_task,
      flow_step: plan.next.flow_step,
      next_task_allowed: plan.next.next_task_allowed,
      proof_status: "approved",
      last_submission_id: `dashboard_${Date.now().toString(36)}`,
      [plan.stampColumn]: new Date().toISOString(),
    });
  } catch (error) {
    throw new StepError("Could not update client progress.", error instanceof Error ? error.message : "");
  }

  const sent: string[] = [];
  const failed: string[] = [];
  let aiPausedNow = false;
  if (sendMessages) {
    // Hand the chat to humans while the messages go out (runs in parallel).
    const pausing = pauseAfterHumanReply(clientId).then(r => { aiPausedNow = r.changed; }).catch(() => undefined);
    const logs: Promise<unknown>[] = [];
    for (const text of plan.messages) {
      try {
        const result = await sendTelegram(clientId, text); // in order: the user must see them in sequence
        sent.push(text);
        logs.push(logAdminMessage(clientId, text, String(result?.message_id || ""), "manual_admin_task", taskId).catch(() => undefined));
      } catch (error) {
        failed.push(error instanceof Error ? error.message : "send failed");
        break;
      }
    }
    await Promise.all([pausing, ...logs]);
  }
  return { completed, next: plan.next, sentCount: sent.length, failed, aiPausedNow };
}
