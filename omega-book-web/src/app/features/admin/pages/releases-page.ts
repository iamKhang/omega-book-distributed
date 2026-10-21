import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { ConfirmationService } from 'primeng/api';
import { ButtonModule } from 'primeng/button';
import { ConfirmDialogModule } from 'primeng/confirmdialog';
import { DialogModule } from 'primeng/dialog';
import { InputTextModule } from 'primeng/inputtext';
import { TableModule } from 'primeng/table';
import { TabsModule } from 'primeng/tabs';
import { TagModule } from 'primeng/tag';
import { TooltipModule } from 'primeng/tooltip';

import { HotkeyService } from '../../../core/hotkeys/hotkey.service';
import type {
  ClientPlatformPolicyDto,
  ClientReleaseAuditAction,
  ClientReleaseDetailDto,
  ClientReleaseDto,
} from '../../../core/api/model';
import { formatDate, formatNumber } from '../../../shared/pipes/format';
import { ListRow } from '../../../shared/ui/list-view';
import { PageHeader } from '../../../shared/ui/page-header';
import { Section } from '../../../shared/ui/section';
import { ReasonDialog, ReasonQuestion } from '../../../shared/ui/reason-dialog';
import { EmptyState, ErrorState, LoadingState } from '../../../shared/ui/states';
import { ask } from '../../../shared/utils/ask';
import { ReleasesStore } from '../data/releases.store';
import {
  RELEASE_ACTIONS,
  appName,
  checkText,
  minimumHint,
  orDash,
  platformName,
  signatureText,
  sizeText,
  statusLabel,
  statusTone,
} from '../data/release-rules';

type Tab = 'releases' | 'platforms' | 'history';

/**
 * Quản trị hệ thống › Phiên bản máy quầy (ClientReleasesView của máy quầy): bản phát hành và chi
 * tiết, tải gói lên, phát hành / thu hồi / xoá bản nháp; nền tảng (bản mới nhất, phiên bản tối
 * thiểu) và máy đang đăng nhập theo phiên bản; nhật ký.
 */
@Component({
  selector: 'ob-releases-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ButtonModule,
    ConfirmDialogModule,
    DialogModule,
    InputTextModule,
    TableModule,
    TabsModule,
    TagModule,
    TooltipModule,
    EmptyState,
    ErrorState,
    ListRow,
    LoadingState,
    PageHeader,
    Section,
    ReasonDialog,
  ],
  providers: [ReleasesStore, ConfirmationService],
  templateUrl: './releases-page.html',
  styleUrl: './releases-page.css',
})
export class ReleasesPage {
  /** Biểu tượng nền tảng (Windows, macOS, Linux). */
  protected platformIcon(id: string | null | undefined): string {
    if (id?.startsWith('win')) return 'pi-microsoft';
    if (id?.startsWith('mac')) return 'pi-apple';
    return 'pi-server';
  }

  protected readonly store = inject(ReleasesStore);
  private readonly confirmation = inject(ConfirmationService);
  protected readonly tab = signal<Tab>('releases');
  protected readonly date = formatDate;
  protected readonly number = formatNumber;
  protected readonly platformName = platformName;
  protected readonly appName = appName;
  protected readonly signatureText = signatureText;
  protected readonly sizeText = sizeText;
  protected readonly statusLabel = statusLabel;
  protected readonly statusTone = statusTone;
  protected readonly checkText = checkText;
  protected readonly orDash = orDash;
  protected readonly minimumHint = minimumHint;
  protected actionText(action: ClientReleaseAuditAction | undefined): string {
    return action ? RELEASE_ACTIONS[action] : '';
  }

  private readonly fileInput = viewChild<ElementRef<HTMLInputElement>>('bundle');

  /** Nền tảng đang chọn ở thẻ "Nền tảng và máy quầy". */
  protected readonly platform = signal<ClientPlatformPolicyDto | null>(null);
  /** Hộp thoại phiên bản tối thiểu. */
  protected readonly minimumFor = signal<ClientPlatformPolicyDto | null>(null);
  protected readonly minimumText = signal('');
  protected readonly minimumProblem = signal<string | null>(null);
  protected readonly withdrawing = signal<ClientReleaseDto | null>(null);
  protected readonly withdrawQuestion = signal<ReasonQuestion | null>(null);

  constructor() {
    void this.store.load();
    inject(HotkeyService).bind('list.refresh', () => this.refresh(), inject(DestroyRef));
  }

  protected setTab(value: unknown): void {
    const tab: Tab = value === 'platforms' || value === 'history' ? value : 'releases';
    this.tab.set(tab);
    if (tab === 'platforms') {
      void this.store.loadUsage();
    } else if (tab === 'history') {
      void this.store.loadHistory(0);
    }
  }

  protected refresh(): void {
    void this.store.load();
    if (this.tab() === 'platforms') {
      void this.store.loadUsage();
    } else if (this.tab() === 'history') {
      void this.store.loadHistory(this.store.history()?.page ?? 0);
    }
  }

  // ---------------------------------------------------------------- tải lên

  protected chooseFile(): void {
    this.fileInput()?.nativeElement.click();
  }

  protected async fileChosen(event: Event): Promise<void> {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (file && (await this.store.upload(file))) {
      this.tab.set('releases');
    }
  }

  // ---------------------------------------------------------------- thao tác trên một bản

  protected rollbackText(detail: ClientReleaseDetailDto): string {
    return `Bản lùi cho ${(detail.rollbackFrom ?? []).join(', ')}`;
  }

  protected async publish(r: ClientReleaseDto): Promise<void> {
    const ok = await ask(this.confirmation, {
      header: `Phát hành ${r.version}?`,
      message:
        `Máy quầy ${platformName(r.platform)} sẽ thấy phiên bản ${r.version} và tự cập nhật khi mở lại ứng dụng.\n\n` +
        'Máy chủ kiểm tra lại SHA-256 của mọi file trước khi phát hành. Muốn lùi lại thì thu hồi rồi phát hành một bản số lớn hơn.',
      acceptLabel: 'Phát hành',
    });
    if (ok) {
      await this.store.publish(r);
    }
  }

  protected askWithdraw(r: ClientReleaseDto): void {
    this.withdrawing.set(r);
    this.withdrawQuestion.set({
      header: `Thu hồi ${r.version}?`,
      message: 'Máy chưa cài sẽ không cài bản này nữa; máy đã cài vẫn giữ tới khi có bản mới hơn.',
    });
  }

  protected async withdraw(reason: string): Promise<void> {
    const r = this.withdrawing();
    if (r && (await this.store.withdraw(r, reason))) {
      this.closeWithdraw();
    }
  }

  protected closeWithdraw(): void {
    this.withdrawing.set(null);
    this.withdrawQuestion.set(null);
  }

  protected async remove(r: ClientReleaseDto): Promise<void> {
    const ok = await ask(this.confirmation, {
      header: `Xoá bản nháp ${r.version}?`,
      message: 'Bản nháp và các file của nó bị xoá khỏi máy chủ.\n\nKhông hoàn tác được.',
      acceptLabel: 'Xoá',
      danger: true,
    });
    if (ok) {
      await this.store.remove(r);
    }
  }

  // ---------------------------------------------------------------- phiên bản tối thiểu

  protected openMinimum(): void {
    const policy = this.platform();
    if (!policy) {
      return;
    }
    this.minimumFor.set(policy);
    this.minimumText.set(policy.minimumVersion ?? '');
    this.minimumProblem.set(null);
  }

  protected async saveMinimum(): Promise<void> {
    const policy = this.minimumFor();
    if (!policy) {
      return;
    }
    const problem = await this.store.setMinimum(policy, this.minimumText());
    this.minimumProblem.set(problem);
    if (!problem) {
      this.minimumFor.set(null);
      // giữ dòng đang chọn theo bản mới của bảng nền tảng
      this.platform.set(this.store.platforms().find((p) => p.platform === policy.platform) ?? null);
    }
  }

  protected historyInfo(): string {
    const h = this.store.history();
    return !h || h.totalElements === 0
      ? ''
      : `Trang ${h.page + 1}/${Math.max(1, h.totalPages)} · ${h.totalElements} dòng`;
  }
}
