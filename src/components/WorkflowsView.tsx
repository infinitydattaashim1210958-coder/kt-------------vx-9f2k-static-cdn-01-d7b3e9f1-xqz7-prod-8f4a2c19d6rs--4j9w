import React, { useRef, useState } from "react";
import { ArrowDown, ArrowUp, Play, Plus, Square, Trash2 } from "lucide-react";
import type { WorkflowDef, WorkflowRunRecord, WorkflowStepType, WorkspaceDoc } from "../types/workspace";
import {
  WORKFLOW_STEP_CATALOG,
  runWorkflow,
  validateWorkflowSteps,
} from "../engines/workflowEngine";
import { bytesToBlob } from "../engines/pdfEngine";
import { getDocBlob } from "../engines/storageEngine";
import { downloadBlob } from "../engines/securityGuards";

interface WorkflowsViewProps {
  workflows: WorkflowDef[];
  history: WorkflowRunRecord[];
  allPdfs: WorkspaceDoc[];
  onChangeWorkflows: (next: WorkflowDef[]) => void;
  onAddHistory: (rec: WorkflowRunRecord) => void;
  onSaveGeneratedPdf: (title: string, bytes: Uint8Array, sourceLabel: string) => Promise<void>;
}

export const WorkflowsView: React.FC<WorkflowsViewProps> = ({
  workflows,
  history,
  allPdfs,
  onChangeWorkflows,
  onAddHistory,
  onSaveGeneratedPdf,
}) => {
  const [selectedId, setSelectedId] = useState(workflows[0]?.id ?? "");
  const [selectedDocIds, setSelectedDocIds] = useState<string[]>([]);
  const [localFiles, setLocalFiles] = useState<File[]>([]);
  const [running, setRunning] = useState(false);
  const [status, setStatus] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const abortRef = useRef<AbortController | null>(null);

  const active = workflows.find((w) => w.id === selectedId) ?? workflows[0];
  const validation = active ? validateWorkflowSteps(active.steps) : { valid: false, errors: ["No workflow selected."] };

  const updateActive = (patch: Partial<WorkflowDef>) => {
    if (!active) return;
    onChangeWorkflows(workflows.map((w) => (w.id === active.id ? { ...w, ...patch } : w)));
  };

  const addWorkflow = () => {
    const wf: WorkflowDef = {
      id: `wf_${Date.now()}`,
      name: "Custom Workflow",
      description: "Describe your automated PDF pipeline.",
      steps: [{ id: `s_${Date.now()}`, type: "sanitize", params: {} }],
      createdAt: Date.now(),
    };
    onChangeWorkflows([wf, ...workflows]);
    setSelectedId(wf.id);
  };

  const addStep = (type: WorkflowStepType) => {
    if (!active) return;
    const meta = WORKFLOW_STEP_CATALOG.find((c) => c.type === type)!;
    updateActive({ steps: [...active.steps, { id: `s_${Date.now()}`, type, params: { ...meta.defaultParams } }] });
  };

  const execute = async () => {
    if (!active) return;
    setRunning(true);
    setError(null);
    setStatus("Starting workflow…");
    const ctrl = new AbortController();
    abortRef.current = ctrl;
    const started = Date.now();
    let inputNames: string[] = [];

    try {
      const inputs: Array<{ name: string; bytes: Uint8Array }> = [];
      if (localFiles.length > 0) {
        for (const f of localFiles) {
          inputs.push({ name: f.name, bytes: new Uint8Array(await f.arrayBuffer()) });
        }
      } else {
        for (const id of selectedDocIds) {
          const doc = allPdfs.find((d) => d.id === id);
          if (!doc) continue;
          const blob = await getDocBlob(doc.id);
          if (blob) inputs.push({ name: `${doc.title}.pdf`, bytes: new Uint8Array(await blob.arrayBuffer()) });
        }
      }
      inputNames = inputs.map((x) => x.name);
      const res = await runWorkflow(active, inputs, {
        signal: ctrl.signal,
        onStep: (i, label) => setStatus(`Running step ${i + 1}/${active.steps.length}: ${label}…`),
      });

      const mime = res.outputFormat === "zip" ? "application/zip" : "application/pdf";
      if (res.outputFormat === "pdf") {
        await onSaveGeneratedPdf(res.outputName.replace(/\.pdf$/i, ""), res.outputBytes, `Workflow: ${active.name}`);
      }
      downloadBlob(bytesToBlob(res.outputBytes, mime), res.outputName);
      setStatus(`Completed "${active.name}" → ${res.outputName}`);
      onAddHistory({
        id: `run_${Date.now()}`,
        workflowId: active.id,
        workflowName: active.name,
        inputNames,
        outputName: res.outputName,
        status: "completed",
        log: res.log,
        durationMs: Date.now() - started,
        ranAt: Date.now(),
      });
    } catch (e) {
      const msg = e instanceof Error ? e.message : "Workflow failed.";
      const cancelled = msg.toLowerCase().includes("cancel");
      setError(msg);
      setStatus(null);
      onAddHistory({
        id: `run_${Date.now()}`,
        workflowId: active.id,
        workflowName: active.name,
        inputNames,
        status: cancelled ? "cancelled" : "failed",
        log: [msg],
        durationMs: Date.now() - started,
        ranAt: Date.now(),
      });
    } finally {
      setRunning(false);
      abortRef.current = null;
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h1 className="font-display text-3xl font-semibold text-[var(--text-ink)]">Workflow Automation</h1>
          <p className="mt-1 text-xs text-[var(--text-body)]">
            Every node executes a real local PDF operation with typed validation, cancellation support, and execution history.
          </p>
        </div>
        <button type="button" onClick={addWorkflow} className="btn-press flex items-center gap-1.5 rounded-lg bg-[var(--primary)] px-3.5 py-2 text-xs font-medium text-[var(--on-primary)]">
          <Plus className="h-3.5 w-3.5" /> New Workflow
        </button>
      </div>

      <div className="grid gap-5 lg:grid-cols-[260px_1fr]">
        <aside className="space-y-2">
          {workflows.map((w) => (
            <button
              key={w.id}
              type="button"
              onClick={() => setSelectedId(w.id)}
              className={`w-full rounded-[10px] border p-3 text-left text-xs ${
                w.id === active?.id
                  ? "border-[var(--primary)] bg-[var(--primary-soft)]"
                  : "border-[var(--border-hairline)] bg-[var(--bg-card)]/80 dark:bg-[var(--bg-card)]/60"
              }`}
            >
              <div className="font-semibold text-[var(--text-ink)]">{w.name}</div>
              <div className="mt-0.5 text-[11px] text-[var(--text-muted)]">{w.steps.length} step(s) · {w.description}</div>
            </button>
          ))}
        </aside>

        {active && (
          <div className="workspace-surface space-y-4 rounded-[14px] p-5 text-xs">
            <div className="flex flex-wrap items-center gap-2">
              <input value={active.name} onChange={(e) => updateActive({ name: e.target.value })} className="flex-1 rounded-lg border border-[var(--border-hairline)] bg-[var(--bg-card)] px-3 py-1.5 text-sm font-medium text-[var(--text-ink)]" />
              <select
                defaultValue=""
                onChange={(e) => {
                  if (e.target.value) {
                    addStep(e.target.value as WorkflowStepType);
                    e.target.value = "";
                  }
                }}
                aria-label="Add step"
                className="rounded-lg border border-[var(--border-strong)] bg-[var(--bg-card)] px-2.5 py-1.5 text-[var(--text-ink)]"
              >
                <option value="">+ Add Step…</option>
                {WORKFLOW_STEP_CATALOG.map((c) => <option key={c.type} value={c.type}>{c.label}</option>)}
              </select>
            </div>

            <div className="space-y-2">
              {active.steps.map((s, i) => {
                const meta = WORKFLOW_STEP_CATALOG.find((c) => c.type === s.type);
                return (
                  <div key={s.id} className="flex flex-wrap items-center gap-2 rounded-[10px] border border-[var(--border-hairline)] p-3">
                    <span className="font-mono-tabular font-semibold text-[var(--primary)]">{i + 1}.</span>
                    <span className="font-medium text-[var(--text-ink)]">{meta?.label ?? s.type}</span>
                    {s.type === "split" && (
                      <input value={String(s.params.range ?? "1-3")} onChange={(e) => updateActive({ steps: active.steps.map((x) => (x.id === s.id ? { ...x, params: { ...x.params, range: e.target.value } } : x)) })} placeholder="1-3" className="font-mono-tabular w-24 rounded border border-[var(--border-hairline)] bg-[var(--bg-card)] px-2 py-1 text-[var(--text-ink)]" />
                    )}
                    {s.type === "rotate" && (
                      <select value={Number(s.params.angle ?? 90)} onChange={(e) => updateActive({ steps: active.steps.map((x) => (x.id === s.id ? { ...x, params: { ...x.params, angle: Number(e.target.value) } } : x)) })} className="rounded border border-[var(--border-hairline)] bg-[var(--bg-card)] px-2 py-1 text-[var(--text-ink)]">
                        <option value={90}>90°</option>
                        <option value={180}>180°</option>
                        <option value={270}>270°</option>
                      </select>
                    )}
                    {s.type === "watermark" && (
                      <input value={String(s.params.text ?? "STUDY COPY")} onChange={(e) => updateActive({ steps: active.steps.map((x) => (x.id === s.id ? { ...x, params: { ...x.params, text: e.target.value } } : x)) })} className="w-36 rounded border border-[var(--border-hairline)] bg-[var(--bg-card)] px-2 py-1 text-[var(--text-ink)]" />
                    )}
                    <div className="ml-auto flex gap-1">
                      <button type="button" disabled={i === 0} onClick={() => { const arr = [...active.steps]; [arr[i - 1], arr[i]] = [arr[i], arr[i - 1]]; updateActive({ steps: arr }); }} aria-label="Move step up" className="rounded p-1 hover:bg-[var(--bg-sunken)] disabled:opacity-30"><ArrowUp className="h-3.5 w-3.5" /></button>
                      <button type="button" disabled={i === active.steps.length - 1} onClick={() => { const arr = [...active.steps]; [arr[i + 1], arr[i]] = [arr[i], arr[i + 1]]; updateActive({ steps: arr }); }} aria-label="Move step down" className="rounded p-1 hover:bg-[var(--bg-sunken)] disabled:opacity-30"><ArrowDown className="h-3.5 w-3.5" /></button>
                      <button type="button" onClick={() => updateActive({ steps: active.steps.filter((x) => x.id !== s.id) })} aria-label="Remove step" className="rounded p-1 text-[var(--status-error)] hover:bg-[var(--status-error-soft)]"><Trash2 className="h-3.5 w-3.5" /></button>
                    </div>
                  </div>
                );
              })}
            </div>

            {!validation.valid && (
              <div className="rounded-lg border border-[var(--status-error)]/30 bg-[var(--status-error-soft)] px-3 py-2 text-[var(--status-error)]">
                {validation.errors.join(" ")}
              </div>
            )}

            <div className="space-y-2 border-t border-[var(--border-hairline)] pt-3">
              <div className="font-medium text-[var(--text-body)]">Select input PDF(s):</div>
              <input type="file" accept=".pdf" multiple onChange={(e) => setLocalFiles(Array.from(e.target.files ?? []))} className="block w-full text-xs" />
              {localFiles.length === 0 && allPdfs.length > 0 && (
                <div className="flex flex-wrap gap-2">
                  {allPdfs.map((d) => (
                    <label key={d.id} className="flex cursor-pointer items-center gap-1.5 rounded-lg border border-[var(--border-hairline)] px-2.5 py-1.5">
                      <input type="checkbox" checked={selectedDocIds.includes(d.id)} onChange={() => setSelectedDocIds((p) => (p.includes(d.id) ? p.filter((x) => x !== d.id) : [...p, d.id]))} />
                      {d.title}
                    </label>
                  ))}
                </div>
              )}
            </div>

            <div className="flex items-center gap-2">
              {!running ? (
                <button type="button" disabled={!validation.valid} onClick={() => void execute()} className="btn-press flex items-center gap-1.5 rounded-lg bg-[var(--status-grounded)] px-4 py-2 font-medium text-white disabled:opacity-50">
                  <Play className="h-3.5 w-3.5" /> Run Workflow
                </button>
              ) : (
                <button type="button" onClick={() => abortRef.current?.abort()} className="flex items-center gap-1.5 rounded-lg bg-[var(--status-error)] px-4 py-2 font-medium text-white">
                  <Square className="h-3.5 w-3.5" /> Cancel
                </button>
              )}
              {status && <span className="text-[var(--primary)]">{status}</span>}
              {error && <span className="text-[var(--status-error)]">{error}</span>}
            </div>
          </div>
        )}
      </div>

      {/* History */}
      {history.length > 0 && (
        <section className="workspace-surface rounded-[14px] p-5 text-xs">
          <h2 className="font-display text-2xl font-semibold text-[var(--text-ink)]">Execution History</h2>
          <div className="mt-3 space-y-2">
            {history.slice(0, 10).map((h) => (
              <div key={h.id} className="rounded-lg border border-[var(--border-hairline)] p-3">
                <div className="flex flex-wrap justify-between gap-2">
                  <span className="font-semibold text-[var(--text-ink)]">{h.workflowName}</span>
                  <span className="font-mono-tabular text-[var(--text-muted)]">{h.status.toUpperCase()} · {h.durationMs}ms</span>
                </div>
                <div className="mt-1 text-[var(--text-body)]">{h.log.join(" | ")}</div>
              </div>
            ))}
          </div>
        </section>
      )}
    </div>
  );
};
