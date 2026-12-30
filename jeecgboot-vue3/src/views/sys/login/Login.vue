<template>
  <div :class="prefixCls" class="relative w-full h-full">
    <AppLocalePicker class="absolute text-white top-4 right-4 enter-x z-10" :showText="false" v-if="!sessionTimeout && showLocale" />
    <AppDarkModeToggle class="absolute top-3 right-16 enter-x z-10" v-if="!sessionTimeout" />

    <div class="container relative h-full mx-auto flex">
      <!-- 左侧：项目主题展示区 -->
      <div class="hidden min-h-full xl:flex xl:flex-col xl:w-7/12 brand-panel -enter-x">
        <div class="brand-glow brand-glow-a"></div>
        <div class="brand-glow brand-glow-b"></div>
        <div class="brand-grid"></div>

        <div class="relative z-10 px-12 pt-8">
          <AppLogo class="brand-logo" />
        </div>

        <div class="relative z-10 my-auto px-12 py-8">
          <div class="brand-badge">
            <span class="badge-dot"></span>
            12 天 Java 全栈实战实训
          </div>
          <div class="mt-6 font-semibold text-white brand-title -enter-x">
            {{ t('sys.login.signInTitle') }}
          </div>
          <div class="mt-4 font-normal brand-desc -enter-x">
            {{ t('sys.login.signInDesc') }}
          </div>

          <div class="mt-10 grid grid-cols-2 gap-4 -enter-x">
            <div v-for="item in highlights" :key="item.title" class="feature-card">
              <div class="feature-index">{{ item.index }}</div>
              <div class="feature-title">{{ item.title }}</div>
              <div class="feature-desc">{{ item.desc }}</div>
            </div>
          </div>

          <div class="mt-8 flex flex-wrap gap-2 -enter-x">
            <span v-for="tag in stack" :key="tag" class="stack-tag">{{ tag }}</span>
          </div>
        </div>

        <div class="relative z-10 px-12 pb-8 brand-footer">
          订单履约 · 库存一致 · 可靠消息 · 分级审批
        </div>
      </div>

      <!-- 右侧：登录表单 -->
      <div class="flex w-full h-full xl:w-5/12 form-panel">
        <div class="w-full px-6 py-6 mx-auto my-auto sm:px-10 xl:px-12">
          <div class="xl:hidden mb-6 text-center">
            <AppLogo :alwaysShowTitle="true" class="mobile-logo" />
          </div>
          <div
            :class="`${prefixCls}-form`"
            class="relative w-full px-5 py-7 mx-auto rounded-lg sm:px-8 xl:px-6 enter-x"
          >
            <LoginForm />
            <RegisterForm />
            <MobileForm />
            <QrCodeForm />
          </div>
          <div class="mt-6 hidden xl:block text-center form-footer">
            订单履约与抢购平台 · 教学实训版
          </div>
        </div>
      </div>
    </div>
  </div>
</template>
<script lang="ts" setup>
  import { AppLogo } from '/@/components/Application';
  import { AppLocalePicker, AppDarkModeToggle } from '/@/components/Application';
  import LoginForm from './LoginForm.vue';
  import RegisterForm from './RegisterForm.vue';
  import MobileForm from './MobileForm.vue';
  import QrCodeForm from './QrCodeForm.vue';
  import { useI18n } from '/@/hooks/web/useI18n';
  import { useDesign } from '/@/hooks/web/useDesign';
  import { useLocaleStore } from '/@/store/modules/locale';
  import { useLoginState } from './useLogin';

  defineProps({
    sessionTimeout: {
      type: Boolean,
    },
  });

  const { prefixCls } = useDesign('login');
  const { t } = useI18n();
  const localeStore = useLocaleStore();
  const showLocale = localeStore.getShowPicker;
  const { handleBackLogin } = useLoginState();
  handleBackLogin();

  const highlights = [
    { index: '01', title: '商品与库存', desc: 'Redis + Lua 原子预扣，库存流水可追溯' },
    { index: '02', title: '订单状态机', desc: '从下单到履约，状态流转强校验留痕' },
    { index: '03', title: '可靠消息与调度', desc: 'RabbitMQ 本地消息表 + xxl-job 补偿对账' },
    { index: '04', title: '审批与对象存储', desc: 'Flowable 分级审批，MinIO 商品图片闭环' },
  ];

  const stack = ['Spring Boot 4', 'Nacos', 'Redis', 'RabbitMQ', 'xxl-job', 'Flowable', 'MinIO', 'Vue3'];
</script>
<style lang="less">
  @prefix-cls: ~'@{namespace}-login';
  @logo-prefix-cls: ~'@{namespace}-app-logo';
  @brand-dark: #071b2f;
  @brand-teal: #0f766e;
  @brand-cyan: #14b8a6;

  html[data-theme='dark'] {
    .@{prefix-cls} {
      .form-panel {
        background: #101a2b;
      }

      .@{prefix-cls}-form {
        background: #162236 !important;
        border-color: #26364f;
      }

      .form-footer {
        color: #8fa4bd;
      }

      .ant-input,
      .ant-input-password {
        background-color: #1e2b40;
        border-color: #334155;
      }

      .ant-btn:not(.ant-btn-link):not(.ant-btn-primary) {
        border-color: #3b4b63;
      }

      .app-iconify {
        color: #fff;
      }
    }
  }

  .@{prefix-cls} {
    min-height: 100%;
    overflow: hidden;
    background: @brand-dark;

    .brand-panel {
      position: relative;
      overflow: hidden;
      background: linear-gradient(145deg, #071b2f 0%, #0b3546 48%, #0f766e 100%);
      color: #fff;
    }

    .brand-glow {
      position: absolute;
      border-radius: 50%;
      filter: blur(80px);
      pointer-events: none;
    }

    .brand-glow-a {
      top: -160px;
      right: -120px;
      width: 460px;
      height: 460px;
      background: rgba(20, 184, 166, 0.28);
    }

    .brand-glow-b {
      bottom: -180px;
      left: -100px;
      width: 420px;
      height: 420px;
      background: rgba(14, 165, 233, 0.22);
    }

    .brand-grid {
      position: absolute;
      inset: 0;
      opacity: 0.12;
      background-image: linear-gradient(rgba(255, 255, 255, 0.35) 1px, transparent 1px),
        linear-gradient(90deg, rgba(255, 255, 255, 0.35) 1px, transparent 1px);
      background-size: 48px 48px;
      mask-image: linear-gradient(180deg, rgba(0, 0, 0, 0.8), transparent 80%);
    }

    .brand-logo {
      img {
        width: 40px;
        height: 40px;
      }

      .@{logo-prefix-cls}__title {
        font-size: 20px;
        font-weight: 700;
        color: #fff;
        letter-spacing: 0.5px;
      }
    }

    .brand-badge {
      display: inline-flex;
      align-items: center;
      gap: 8px;
      padding: 6px 14px;
      border-radius: 999px;
      border: 1px solid rgba(153, 246, 228, 0.35);
      background: rgba(15, 118, 110, 0.35);
      color: #ccfbf1;
      font-size: 13px;
      letter-spacing: 0.4px;
    }

    .badge-dot {
      width: 7px;
      height: 7px;
      border-radius: 50%;
      background: #5eead4;
      box-shadow: 0 0 8px #5eead4;
    }

    .brand-title {
      font-size: 38px;
      line-height: 1.25;
      letter-spacing: 1px;
      text-shadow: 0 4px 20px rgba(0, 0, 0, 0.18);
    }

    .brand-desc {
      max-width: 520px;
      font-size: 15px;
      line-height: 1.8;
      color: rgba(224, 242, 254, 0.86);
    }

    .feature-card {
      position: relative;
      padding: 16px 18px;
      border-radius: 10px;
      border: 1px solid rgba(204, 251, 241, 0.18);
      background: rgba(255, 255, 255, 0.07);
      backdrop-filter: blur(6px);
    }

    .feature-index {
      font-size: 11px;
      font-weight: 700;
      color: #5eead4;
      letter-spacing: 1px;
    }

    .feature-title {
      margin-top: 4px;
      font-size: 15px;
      font-weight: 600;
      color: #fff;
    }

    .feature-desc {
      margin-top: 4px;
      font-size: 12px;
      line-height: 1.6;
      color: rgba(224, 242, 254, 0.72);
    }

    .stack-tag {
      padding: 4px 10px;
      border-radius: 4px;
      background: rgba(7, 27, 47, 0.42);
      border: 1px solid rgba(204, 251, 241, 0.16);
      color: rgba(224, 242, 254, 0.82);
      font-size: 11px;
      letter-spacing: 0.3px;
    }

    .brand-footer {
      font-size: 12px;
      color: rgba(224, 242, 254, 0.6);
      letter-spacing: 1px;
    }

    .form-panel {
      background: linear-gradient(180deg, #f5f9fb 0%, #eef4f7 100%);
    }

    .@{prefix-cls}-form {
      max-width: 440px;
      background: #fff;
      border: 1px solid #e2ebf0;
      box-shadow: 0 12px 40px rgba(7, 27, 47, 0.08);
    }

    .form-footer {
      font-size: 12px;
      color: #7b90a3;
      letter-spacing: 0.5px;
    }

    .mobile-logo {
      justify-content: center;

      img {
        width: 36px;
        height: 36px;
      }

      .@{logo-prefix-cls}__title {
        color: @brand-teal;
        font-size: 18px;
        font-weight: 700;
      }
    }

    .@{logo-prefix-cls} {
      &__title {
        color: #fff;
      }
    }

    &-sign-in-way {
      .anticon {
        font-size: 22px;
        color: #888;
        cursor: pointer;

        &:hover {
          color: @brand-teal;
        }
      }
    }

    input:not([type='checkbox']) {
      min-width: 360px;

      @media (max-width: @screen-xl) {
        min-width: 320px;
      }

      @media (max-width: @screen-lg) {
        min-width: 260px;
      }

      @media (max-width: @screen-md) {
        min-width: 240px;
      }

      @media (max-width: @screen-sm) {
        min-width: 160px;
      }
    }

    .@{namespace}-countdown-input input {
      min-width: unset;
    }

    .ant-divider-inner-text {
      font-size: 12px;
      color: @text-color-secondary;
    }

    @media (max-width: @screen-xl) {
      .form-panel {
        background: linear-gradient(145deg, #071b2f 0%, #0b3546 55%, #0f766e 100%);
      }
    }
  }
</style>
