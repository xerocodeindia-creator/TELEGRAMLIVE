import { IS_AISHA } from "@/lib/brand";
/** v6.9 server (26 Dec 2026): an ID whose name begins with "Training" (made on the Team IDs page) is a practice login. */
export const isTraining = (name: string) => !IS_AISHA && /^training/i.test(name.trim());
