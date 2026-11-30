import { createPortal } from "react-dom";
import { Bot, Check } from "lucide-react";

export function AssistantBubble({ onOpen, hasData }) {
  return createPortal(
    <button className="asst-fab" onClick={onOpen} title="Ouvrir l'assistant ERP">
      <Bot size={26} color="#fff" />
      {hasData && (
        <div className="asst-fab-badge">
          <Check size={10} />
        </div>
      )}
      <span className="asst-tooltip">Assistant ERP</span>
    </button>,
    document.body,
  );
}
