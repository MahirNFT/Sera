import { ImageResponse } from "next/og";
export const alt =
  "Sera — a professional network for your identity, ideas, projects and opportunities";
export const size = { width: 1200, height: 630 };
export const contentType = "image/png";
export default function Image() {
  return new ImageResponse(
    <div
      style={{
        display: "flex",
        flexDirection: "column",
        justifyContent: "space-between",
        width: "100%",
        height: "100%",
        padding: "76px",
        background: "#f3f6f5",
        color: "#111827",
        fontFamily: "sans-serif",
        border: "1px solid #d8e2df",
      }}
    >
      <div
        style={{
          display: "flex",
          fontSize: 58,
          fontWeight: 800,
          color: "#0d7c86",
          letterSpacing: "-0.06em",
        }}
      >
        Sera
      </div>
      <div style={{ display: "flex", flexDirection: "column", gap: 24 }}>
        <div
          style={{
            display: "flex",
            fontSize: 68,
            fontWeight: 700,
            maxWidth: 1000,
            lineHeight: 1.1,
          }}
        >
          A career is more than a title.
        </div>
        <div style={{ display: "flex", fontSize: 27, color: "#52666c" }}>
          Professional identity · Ideas &amp; projects · People &amp; opportunities
        </div>
      </div>
      <div style={{ display: "flex", fontSize: 20, color: "#7c3aed" }}>
        Connect. Create. Grow.
      </div>
    </div>,
    size,
  );
}
