import { ConfirmationService } from 'primeng/api';

export interface Question {
  readonly header: string;
  readonly message: string;
  readonly acceptLabel: string;
  readonly danger?: boolean;
  readonly rejectLabel?: string;
  /** Chỉ báo (Dialogs.warning của máy quầy): một nút đóng, không có nút quay lại. */
  readonly notice?: boolean;
}

/** Hỏi xác nhận (như Dialogs.confirm của máy quầy); `true` khi người dùng đồng ý (báo: khi đóng). */
export function ask(confirmation: ConfirmationService, question: Question): Promise<boolean> {
  return new Promise((resolve) => {
    confirmation.confirm({
      header: question.header,
      message: question.message,
      acceptLabel: question.acceptLabel,
      rejectLabel: question.rejectLabel ?? 'Quay lại',
      rejectVisible: !question.notice,
      acceptButtonStyleClass: question.danger ? 'p-button-danger' : undefined,
      rejectButtonStyleClass: 'p-button-secondary p-button-text',
      accept: () => resolve(true),
      reject: () => resolve(false),
    });
  });
}
