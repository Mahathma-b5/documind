import { Button } from "@/components/ui/button";
import { statusLabel, type DocumentSummary } from "@/lib/documents";

type DocumentListProps = {
  documents: DocumentSummary[];
  error: string | null;
  pendingDeleteId: string | null;
  onAskDelete: (id: string) => void;
  onConfirmDelete: (id: string) => void;
  onCancelDelete: () => void;
};

export function DocumentList({
  documents,
  error,
  pendingDeleteId,
  onAskDelete,
  onConfirmDelete,
  onCancelDelete,
}: DocumentListProps) {
  if (error) {
    return (
      <p role="alert" className="text-sm text-destructive">
        {error}
      </p>
    );
  }
  if (documents.length === 0) {
    return <p className="text-sm text-muted-foreground">No documents yet.</p>;
  }

  return (
    <ul className="flex flex-col gap-3">
      {documents.map((document) => {
        const confirming = pendingDeleteId === document.id;
        return (
          <li
            key={document.id}
            className="flex flex-col gap-2 rounded-lg border border-border px-3 py-3 sm:flex-row sm:items-center sm:justify-between"
          >
            <div className="min-w-0">
              <p className="truncate text-sm font-medium">{document.filename}</p>
              <p className="text-xs text-muted-foreground">
                <span data-status={document.status}>{statusLabel[document.status]}</span>
                {document.pageCount != null ? ` · ${document.pageCount} pages` : null}
                {` · ${document.chunkCount} ${document.chunkCount === 1 ? "chunk" : "chunks"}`}
              </p>
              {document.status === "FAILED" && document.errorMessage ? (
                <p className="text-xs text-destructive">{document.errorMessage}</p>
              ) : null}
            </div>
            {confirming ? (
              <div className="flex gap-2">
                <Button type="button" variant="destructive" onClick={() => onConfirmDelete(document.id)}>
                  Confirm delete {document.filename}
                </Button>
                <Button type="button" variant="outline" onClick={onCancelDelete}>
                  Cancel
                </Button>
              </div>
            ) : (
              <Button type="button" variant="outline" onClick={() => onAskDelete(document.id)}>
                Delete {document.filename}
              </Button>
            )}
          </li>
        );
      })}
    </ul>
  );
}
