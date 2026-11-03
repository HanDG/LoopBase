module.exports = {
  "baseUrl": "http://172.19.154.252:18981",
  "fakeIdentity": true,
  "fakeMemberAuthorization": true,
  "phoneAuthorizationEnabled": false,
  "simIdentities": [
    "entry-owner",
    "entry-dentist",
    "entry-b234-staff",
    "entry-b234-unbound"
  ],
  "memberFixtures": [
    {
      "label": "B234兑换人工客户",
      "loginCode": "b234-flow-login",
      "phoneAuthorizationCode": "b234-flow-phone",
      "reloginCode": "dev:openid:entry-b234-flow"
    },
    {
      "label": "人工客户甲",
      "loginCode": "entry-a-login",
      "phoneAuthorizationCode": "entry-a-phone",
      "reloginCode": "dev:openid:entry-member-a"
    },
    {
      "label": "联合实测100/60客户",
      "loginCode": "joint-flow-login",
      "phoneAuthorizationCode": "joint-flow-phone",
      "reloginCode": "dev:openid:entry-joint-flow"
    },
    {
      "label": "联合实测姓名新客户",
      "loginCode": "joint-name-login",
      "phoneAuthorizationCode": "joint-name-phone",
      "reloginCode": "dev:openid:entry-joint-name"
    },
    {
      "label": "联合实测多诊所客户",
      "loginCode": "joint-multi-login",
      "phoneAuthorizationCode": "joint-multi-phone",
      "reloginCode": "dev:openid:entry-joint-multi"
    }
  ],
  "storage": {
    "token": "loopbase_b234_baseline_token",
    "simIdentity": "loopbase_b234_baseline_identity"
  }
};
