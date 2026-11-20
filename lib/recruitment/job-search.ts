import { workTypes } from "./validation";

export const JOB_PAGE_SIZE = 20;
export const jobWorkTypes = workTypes;

type SearchValue = string | string[] | undefined;
type RawJobSearch = {
  q?: SearchValue;
  location?: SearchValue;
  company?: SearchValue;
  type?: SearchValue;
  sort?: SearchValue;
  page?: SearchValue;
};

/** Treat query parameters as untrusted; Next.js also permits repeated keys. */
export function parseJobSearchParams(params: RawJobSearch) {
  const clean = (value: SearchValue) =>
    typeof value === "string" ? value.trim().slice(0, 100) : "";
  const typeValue = clean(params.type);
  const rawPage = clean(params.page);
  const numericPage = /^\d{1,4}$/.test(rawPage) ? Number(rawPage) : 1;
  const page = Math.max(1, Math.min(1000, numericPage));
  return {
    q: clean(params.q),
    location: clean(params.location),
    company: clean(params.company),
    type: workTypes.includes(typeValue as (typeof workTypes)[number]) ? typeValue : "",
    sort: clean(params.sort) === "oldest" ? "oldest" : "newest",
    page,
  };
}

/** PostgREST .range() includes both endpoints; every page must be exactly 20 rows. */
export function jobPageRange(page: number) {
  const safePage = Number.isSafeInteger(page) ? Math.max(1, Math.min(1000, page)) : 1;
  const from = (safePage - 1) * JOB_PAGE_SIZE;
  return { from, to: from + JOB_PAGE_SIZE - 1 };
}
