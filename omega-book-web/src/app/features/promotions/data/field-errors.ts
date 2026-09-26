import { toProblem } from '../../../core/errors/problem';

/**
 * Lỗi máy chủ của một biểu mẫu (FieldTargets của máy quầy): lỗi theo trường có ô thì hiện dưới ô,
 * lỗi còn lại (không có ô, hoặc không theo trường) gộp thành một dòng chung.
 */
export function splitServerErrors(
  error: unknown,
  fields: readonly string[],
): { readonly fields: Record<string, string>; readonly general: string | null } {
  const problem = toProblem(error);
  const placed: Record<string, string> = {};
  const rest: string[] = [];
  for (const [key, message] of Object.entries(problem.fieldErrors)) {
    if (fields.includes(key)) {
      placed[key] = message;
    } else {
      rest.push(message);
    }
  }
  if (Object.keys(problem.fieldErrors).length === 0) {
    rest.push(problem.message);
  }
  return { fields: placed, general: rest.length > 0 ? rest.join('\n') : null };
}
