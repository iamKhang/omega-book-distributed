import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  afterNextRender,
  computed,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { ButtonModule } from 'primeng/button';
import { InputTextModule } from 'primeng/inputtext';
import { SelectButtonModule } from 'primeng/selectbutton';
import { TagModule } from 'primeng/tag';
import { TextareaModule } from 'primeng/textarea';

import { AccessService } from '../../../core/access/access.service';
import type { ReturnType as ReturnKind } from '../../../core/api/model';
import { formatDate, formatMoney, formatNumber } from '../../../shared/pipes/format';
import { PageHeader } from '../../../shared/ui/page-header';
import { EmptyState, LoadingState } from '../../../shared/ui/states';
import { Breakdown, MoneyBox } from '../../../shared/ui/money-box';
import { ReturnStepper, WizardStep } from '../components/return-stepper';
import { CreateReturnStore, ReturnField, STEP_NAMES, STEPS } from '../data/create-return.store';
import { REASON_MAX } from '../data/return-draft';
import { createdMessage, customerText, headline, orderHeadline } from '../data/order-text';

/** Gợi ý ngắn dưới tên từng bước của thanh bước. */
const STEP_HINTS = [
  'Quét mã trên hoá đơn',
  'Số lượng, hàng lỗi',
  'Hoàn tiền hay đổi sang hàng khác',
  'Lí do và tài khoản nhận',
];

/**
 * Tạo đơn đổi trả (CreateReturnView của máy quầy, thay ReturnOrder_GUI): bốn bước Hoá đơn → Hàng
 * trả → Hình thức → Xác nhận, cột "Tóm tắt" bên phải luôn hiện số tiền máy chủ tính. Mở từ Quản lí
 * đơn bán với `?bill=HD...` thì tìm sẵn hoá đơn đó.
 */
@Component({
  selector: 'ob-create-return-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    FormsModule,
    ButtonModule,
    InputTextModule,
    SelectButtonModule,
    TagModule,
    TextareaModule,
    PageHeader,
    EmptyState,
    LoadingState,
    MoneyBox,
    Breakdown,
    ReturnStepper,
  ],
  providers: [CreateReturnStore],
  templateUrl: './create-return-page.html',
  styleUrl: './create-return-page.css',
})
export class CreateReturnPage {
  protected readonly store = inject(CreateReturnStore);
  private readonly access = inject(AccessService);
  private readonly router = inject(Router);

  protected readonly steps: WizardStep[] = STEP_NAMES.map((name, i) => ({
    index: i + 1,
    name,
    hint: STEP_HINTS[i],
  }));
  protected readonly lastStep = STEPS;
  protected readonly reasonMax = REASON_MAX;
  protected readonly types = [
    { label: 'Trả hàng (hoàn tiền)', value: 'REFUND' as ReturnKind },
    { label: 'Đổi hàng', value: 'EXCHANGE' as ReturnKind },
  ];

  protected readonly billCode = signal('');
  protected readonly exchangeCode = signal('');
  protected readonly exchangeQuantity = signal(1);

  private readonly billInput = viewChild<ElementRef<HTMLInputElement>>('billInput');
  private readonly exchangeInput = viewChild<ElementRef<HTMLInputElement>>('exchangeInput');

  protected readonly money = formatMoney;
  protected readonly number = formatNumber;
  protected readonly date = formatDate;
  protected readonly customerText = customerText;
  protected readonly orderHeadline = orderHeadline;
  protected readonly createdMessage = createdMessage;

  protected readonly canOpenList = computed(() => this.access.canAnywhere('RETURN_VIEW'));

  /** Số tiền ở cột tóm tắt (chỉ khi khớp lựa chọn hiện tại). */
  protected readonly quoteHeadline = computed(() => {
    const quote = this.store.quote();
    return quote && this.store.quoteFresh() ? headline(quote.refund, quote.amountDue) : null;
  });
  protected readonly quoteRows = computed<[string, string][]>(() => {
    const quote = this.store.quote();
    if (!quote) {
      return [];
    }
    const rows: [string, string][] = [['Tiền hàng trả', formatMoney(quote.returnValue)]];
    if (this.store.type() === 'EXCHANGE') {
      rows.push(['Tiền hàng đổi', formatMoney(quote.exchangeValue)]);
    }
    return rows;
  });

  /** Hàng khách nhận (mã → SL) kèm giá máy chủ đã tính, như renderType của máy quầy. */
  protected readonly receivedRows = computed(() => {
    const draft = this.store.draft();
    if (!draft) {
      return [];
    }
    const swaps = draft.defectSwaps();
    const manual = draft.exchange();
    const priced = this.store.quoteFresh() ? (this.store.quote()?.exchangeItems ?? []) : [];
    return [...draft.received()].map(([productId, quantity]) => {
      const line = priced.find((item) => item.productId === productId) ?? null;
      return {
        productId,
        quantity,
        name: line?.productName ?? productId,
        meta:
          `${productId} · SL ${quantity}` +
          (line
            ? ` · ${formatMoney(line.unitPrice)}/SP` +
              (line.unitDiscount > 0 ? ` (giảm ${formatMoney(line.unitDiscount)})` : '')
            : ''),
        total: line ? formatMoney(line.lineTotal) : '…',
        swap: swaps.has(productId),
        removable: manual.has(productId),
      };
    });
  });

  /** Dòng đã chọn trả (bảng "Kiểm tra lại"). */
  protected readonly reviewLines = computed(() => {
    const draft = this.store.draft();
    if (!draft) {
      return [];
    }
    return draft.lines
      .map((line, index) => ({
        line,
        quantity: draft.quantity(index),
        restock: draft.restock(index),
        damaged: draft.damaged(index),
      }))
      .filter((row) => row.quantity > 0);
  });

  protected readonly voucherCode = computed(() => this.store.fullBill()?.voucherCode ?? null);
  protected readonly wholeBill = computed(() => this.store.draft()?.returnsWholeBill() ?? false);
  protected readonly typeLocked = computed(() => {
    const draft = this.store.draft();
    return !draft || !draft.editable || draft.hasDefectSwaps();
  });

  constructor() {
    const bill = inject(ActivatedRoute).snapshot.queryParamMap.get('bill');
    afterNextRender(() => {
      if (bill) {
        this.billCode.set(bill);
        void this.find();
      } else {
        this.billInput()?.nativeElement.focus();
      }
    });
  }

  protected async find(): Promise<void> {
    const found = await this.store.findBill(this.billCode());
    if (found && this.store.draft()?.editable) {
      this.billInput()?.nativeElement.select();
    }
  }

  protected go(step: number): void {
    if (this.store.go(step) && step === 3) {
      setTimeout(() => this.exchangeInput()?.nativeElement.focus());
    }
  }

  protected numberOf(event: Event): number {
    const value = Number((event.target as HTMLInputElement).value);
    return Number.isFinite(value) ? Math.trunc(value) : 0;
  }

  protected changeQuantity(index: number, event: Event): void {
    this.store.changeQuantity(index, this.numberOf(event));
  }

  protected changeRestock(index: number, event: Event): void {
    this.store.changeRestock(index, this.numberOf(event));
  }

  protected damagedText(index: number): string {
    const draft = this.store.draft();
    if (!draft || draft.quantity(index) === 0) {
      return '';
    }
    const broken = draft.damaged(index);
    return broken === 0 ? 'Không có hàng lỗi' : `Hàng lỗi: ${broken}`;
  }

  protected amountText(index: number): string {
    const draft = this.store.draft();
    if (!draft) {
      return '';
    }
    const quantity = draft.quantity(index);
    const line = draft.lines[index];
    return quantity === 0
      ? ''
      : line.defectExchangeOnly
        ? 'Đổi 1-1'
        : '≈ ' + formatMoney(line.unitRefund * quantity);
  }

  protected async addExchange(): Promise<void> {
    const quantity = Math.max(1, Math.trunc(this.exchangeQuantity() || 1));
    if (await this.store.addExchange(this.exchangeCode(), quantity)) {
      this.exchangeCode.set('');
      this.exchangeQuantity.set(1);
    }
    this.exchangeInput()?.nativeElement.focus();
  }

  protected setField(field: ReturnField, event: Event): void {
    this.store.setField(field, (event.target as HTMLInputElement).value);
  }

  protected openList(): void {
    void this.router.navigateByUrl('/sales/returns');
  }

  protected startOver(): void {
    this.store.startOver();
    this.billCode.set('');
    setTimeout(() => this.billInput()?.nativeElement.focus());
  }
}
